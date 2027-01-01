/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import me.zhanghai.android.files.provider.sftp.client.SecurityProviderHelper
import org.bouncycastle.asn1.pkcs.EncryptedPrivateKeyInfo
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * A file of keys: PKCS#12 (`.p12`, `.pfx`, and the `.jks` and `.keystore` of today), BKS, and the
 * old format of Java, which Android cannot read by itself.
 */
internal class KeystoreFile private constructor(
    /** Those with a private key. */
    val aliases: List<String>,
    private val read: (alias: String, password: CharArray) -> Pair<PrivateKey, X509Certificate>?
) {
    /** @throws IOException if [password] is not the one of the key. */
    @Throws(IOException::class)
    fun key(alias: String, password: String): Pair<PrivateKey, X509Certificate> =
        try {
            read(alias, password.toCharArray())
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e)
        } ?: throw IOException("no key in $alias")

    companion object {
        private const val JKS_MAGIC = 0xFEEDFEED.toInt()

        fun isKeystore(fileName: String): Boolean =
            fileName.substringAfterLast('.', "").lowercase() in setOf("jks", "keystore", "bks", "p12", "pfx")

        /** @throws IOException if [password] is not the one of the file, or it is not one of keys. */
        @Throws(IOException::class)
        fun open(bytes: ByteArray, password: String): KeystoreFile {
            if (bytes.size > 4 && DataInputStream(ByteArrayInputStream(bytes)).readInt() == JKS_MAGIC) return openJks(bytes, password)
            var failure: Exception? = null
            for ((type, isOwn) in listOf("PKCS12" to false, "PKCS12" to true, "BKS" to true)) {
                try {
                    // The one of the app knows newer ciphers than an old Android.
                    if (isOwn) SecurityProviderHelper.ensureInitialized()
                    val store = if (isOwn) KeyStore.getInstance(type, "BC") else KeyStore.getInstance(type)
                    store.load(ByteArrayInputStream(bytes), password.toCharArray())
                    return KeystoreFile(store.aliases().toList().filter { store.isKeyEntry(it) }) { alias, keyPassword ->
                        val key = store.getKey(alias, keyPassword) as? PrivateKey
                        val certificate = store.getCertificate(alias) as? X509Certificate
                        if (key != null && certificate != null) key to certificate else null
                    }
                } catch (e: Exception) {
                    if (failure == null) failure = e
                }
            }
            throw failure as? IOException ?: IOException(failure)
        }

        private fun sha1(vararg parts: ByteArray): ByteArray =
            MessageDigest.getInstance("SHA-1").run { parts.forEach { update(it) }; digest() }

        /** As that format takes the passwords: two bytes for each character. */
        private fun CharArray.toBytes(): ByteArray = ByteArray(size * 2) { i -> (this[i / 2].code shr (if (i % 2 == 0) 8 else 0)).toByte() }

        private fun openJks(bytes: ByteArray, password: String): KeystoreFile {
            val body = bytes.copyOf(bytes.size - 20)
            if (!sha1(password.toCharArray().toBytes(), "Mighty Aphrodite".toByteArray(), body)
                    .contentEquals(bytes.copyOfRange(bytes.size - 20, bytes.size))
            ) throw IOException("the password is not the one of the keystore")
            val input = DataInputStream(ByteArrayInputStream(body))
            input.readInt()
            val version = input.readInt()
            val certificates = CertificateFactory.getInstance("X.509")
            fun block(): ByteArray {
                val size = input.readInt()
                if (size < 0 || size > input.available()) throw IOException("damaged keystore")
                return ByteArray(size).also { input.readFully(it) }
            }
            fun certificate(): X509Certificate {
                if (version == 2) input.readUTF()
                return certificates.generateCertificate(ByteArrayInputStream(block())) as X509Certificate
            }
            val keys = LinkedHashMap<String, Pair<ByteArray, X509Certificate>>()
            repeat(input.readInt()) {
                val isKey = input.readInt() == 1
                val alias = input.readUTF()
                input.readLong()
                if (isKey) {
                    val key = block()
                    val chain = List(input.readInt()) { certificate() }
                    chain.firstOrNull()?.let { keys[alias] = key to it }
                } else {
                    certificate()
                }
            }
            return KeystoreFile(keys.keys.toList()) { alias, keyPassword ->
                keys[alias]?.let { (key, certificate) -> SigningKeys.readPrivateKey(decryptJks(key, keyPassword)) to certificate }
            }
        }

        /** 20 bytes of salt, the key, and the 20 bytes that say whether the password is right. */
        private fun decryptJks(key: ByteArray, password: CharArray): ByteArray {
            val data = EncryptedPrivateKeyInfo.getInstance(key).encryptedData
            val secret = password.toBytes()
            val plain = ByteArray(data.size - 40)
            var mask = data.copyOf(20)
            for (i in plain.indices) {
                if (i % 20 == 0) mask = sha1(secret, mask)
                plain[i] = (data[20 + i].toInt() xor mask[i % 20].toInt()).toByte()
            }
            if (!sha1(secret, plain).contentEquals(data.copyOfRange(data.size - 20, data.size))) {
                throw IOException("the password is not the one of the key")
            }
            return plain
        }
    }
}
