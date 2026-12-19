package org.screenloop.shared

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.crypto.AEADBadTagException

class CryptoManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `encrypts and decrypts with a random iv per operation`() {
        val crypto = CryptoManager(tempFolder.newFolder("crypto"))
        val plaintext = "Bearer token secreto".encodeToByteArray()

        val first = crypto.encrypt(plaintext)
        val second = crypto.encrypt(plaintext)

        assertFalse(first.contentEquals(second))
        assertFalse(first.decodeToString().contains("token secreto"))
        assertArrayEquals(plaintext, crypto.decrypt(first))
        assertArrayEquals(plaintext, crypto.decrypt(second))
    }

    @Test
    fun `persists the key between instances`() {
        val dir = tempFolder.newFolder("crypto-persist")
        val ciphertext = CryptoManager(dir).encrypt("hola".encodeToByteArray())

        val other = CryptoManager(dir)
        assertArrayEquals("hola".encodeToByteArray(), other.decrypt(ciphertext))
    }

    @Test
    fun `rejects tampered ciphertext`() {
        val crypto = CryptoManager(tempFolder.newFolder("crypto-tamper"))
        val ciphertext = crypto.encrypt("datos".encodeToByteArray())
        ciphertext[ciphertext.lastIndex] = (ciphertext.last().toInt() xor 0x01).toByte()

        assertThrows(AEADBadTagException::class.java) {
            crypto.decrypt(ciphertext)
        }
    }
}
