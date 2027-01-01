/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Two keystores made with keytool: one of today and one of the old format of Java. */
class KeystoreFileTest {
    private fun bytes(name: String) = javaClass.getResourceAsStream("/keystores/$name")!!.readBytes()

    @Test
    fun `the old format of Java is read, with another password for the key`() {
        val store = KeystoreFile.open(bytes("old.jks"), "almacen1")
        assertEquals(listOf("mia"), store.aliases)
        val (key, certificate) = store.key("mia", "llave12")
        assertEquals("CN=Test", certificate.subjectX500Principal.name)
        assertTrue(SigningKeys.matches(key, certificate))
        assertThrows(IOException::class.java) { store.key("mia", "almacen1") }
        assertThrows(IOException::class.java) { KeystoreFile.open(bytes("old.jks"), "otra") }
    }

    @Test
    fun `the keystores of today have several keys`() {
        val store = KeystoreFile.open(bytes("new.jks"), "almacen1")
        assertEquals(setOf("mia", "otra"), store.aliases.toSet())
        for (alias in store.aliases) {
            val (key, certificate) = store.key(alias, "almacen1")
            assertTrue(alias, SigningKeys.matches(key, certificate))
        }
        assertEquals("EC", store.key("otra", "almacen1").first.algorithm)
        assertThrows(IOException::class.java) { KeystoreFile.open(bytes("new.jks"), "otra") }
    }

    @Test
    fun `other files are not keystores`() {
        for (bytes in listOf(ByteArray(0), ByteArray(3), "hello, this is a text".toByteArray(), bytes("old.jks").copyOf(300))) {
            assertThrows(IOException::class.java) { KeystoreFile.open(bytes, "almacen1") }
        }
        assertTrue(KeystoreFile.isKeystore("Release.JKS"))
        assertFalse(KeystoreFile.isKeystore("jks"))
    }
}
