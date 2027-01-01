/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/** The key of this device. The others know it by the [fingerprint] of its certificate. */
internal class Identity private constructor(private val key: PrivateKey, private val certificate: X509Certificate) {
    val fingerprint: String = fingerprint(certificate)

    /** For both sides of a connection: with [expected], only the device that has that fingerprint. */
    fun context(expected: String? = null): SSLContext = SSLContext.getInstance("TLS").apply {
        init(arrayOf(Keys()), arrayOf(Trust(expected)), null)
    }

    /** There is one key: it is given whatever the other side says it wants. */
    private inner class Keys : X509ExtendedKeyManager() {
        override fun getClientAliases(type: String?, issuers: Array<Principal>?) = arrayOf(ALIAS)
        override fun getServerAliases(type: String?, issuers: Array<Principal>?) = arrayOf(ALIAS)
        override fun chooseClientAlias(types: Array<String>?, issuers: Array<Principal>?, socket: Socket?) =
            ALIAS.takeIf { types == null || types.any { it.startsWith("RSA") } }
        override fun chooseServerAlias(type: String?, issuers: Array<Principal>?, socket: Socket?) =
            ALIAS.takeIf { type == null || type.startsWith("RSA") }
        override fun chooseEngineClientAlias(types: Array<String>?, issuers: Array<Principal>?, engine: SSLEngine?) =
            chooseClientAlias(types, issuers, null)
        override fun chooseEngineServerAlias(type: String?, issuers: Array<Principal>?, engine: SSLEngine?) =
            chooseServerAlias(type, issuers, null)
        override fun getCertificateChain(alias: String?) = arrayOf(certificate)
        override fun getPrivateKey(alias: String?) = key
    }

    /** All of them sign their own certificate: what counts is which one it is. */
    private class Trust(private val expected: String?) : X509TrustManager {
        private fun check(chain: Array<X509Certificate>?) {
            val certificate = chain?.firstOrNull() ?: throw CertificateException("No certificate")
            // Not its dates: with a clock that is wrong, which many have, two devices could not talk.
            if (expected != null && !expected.equals(fingerprint(certificate), true)) throw CertificateException("Another device")
        }

        override fun checkClientTrusted(chain: Array<X509Certificate>?, type: String?) = check(chain)
        override fun checkServerTrusted(chain: Array<X509Certificate>?, type: String?) = check(chain)
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    companion object {
        private const val ALIAS = "localsend"
        private const val YEAR_MS = 365L * 24 * 60 * 60 * 1000

        fun fingerprint(certificate: X509Certificate): String =
            MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString("") { "%02X".format(it) }

        /** The one in [file], or a new one: making it takes a moment. */
        @Throws(IOException::class)
        fun get(file: File): Identity = load(file) ?: create().also { it.save(file) }

        private fun load(file: File): Identity? = try {
            val bytes = file.readBytes()
            val size = BigInteger(bytes.copyOf(4)).toInt()
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes.copyOfRange(4, 4 + size)))
            val certificate = CertificateFactory.getInstance("X.509")
                .generateCertificate(bytes.inputStream(4 + size, bytes.size - 4 - size)) as X509Certificate
            certificate.checkValidity()
            Identity(key, certificate)
        } catch (e: Exception) {
            // It is not there, or not whole: with another key, the others see a new device.
            null
        }

        private fun create(): Identity {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Name("CN=LocalSend User")
            val now = System.currentTimeMillis()
            // From before: the clock of the other device may be slow.
            val builder = JcaX509v3CertificateBuilder(
                name, BigInteger.valueOf(now), Date(now - YEAR_MS), Date(now + 30 * YEAR_MS), name, pair.public
            )
            val holder = builder.build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private))
            return Identity(pair.private, JcaX509CertificateConverter().getCertificate(holder))
        }
    }

    private fun save(file: File) {
        val encoded = key.encoded
        val part = File(file.path + ".new")
        part.outputStream().use {
            it.write(byteArrayOf((encoded.size shr 24).toByte(), (encoded.size shr 16).toByte(), (encoded.size shr 8).toByte(), encoded.size.toByte()))
            it.write(encoded)
            it.write(certificate.encoded)
        }
        if (!part.renameTo(file)) throw IOException("Cannot write $file")
    }
}
