package org.screenloop.shared

import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifra y descifra datos locales con AES-GCM.
 *
 * La clave se genera una sola vez y se guarda en [keyFile] con permisos de solo
 * propietario. Cada operación usa un IV aleatorio de 12 bytes con
 * [SecureRandom], prepuesto al criptograma; el tag de autenticación de 128 bits
 * que agrega GCM queda al final del resultado, de modo que cualquier alteración
 * del archivo hace fallar el descifrado.
 *
 * @param keyDir carpeta privada de la aplicación donde se guarda la clave.
 */
class CryptoManager(keyDir: File) {

    private val lock = Any()
    private val keyFile = File(keyDir, KEY_FILE_NAME)
    private val key: SecretKey by lazy { loadOrCreateKey() }

    /**
     * Cifra el texto indicado.
     *
     * @param plaintext bytes en claro.
     * @return IV aleatorio seguido del texto cifrado y su tag GCM.
     */
    fun encrypt(plaintext: ByteArray): ByteArray {
        val iv = ByteArray(IV_SIZE)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return iv + cipher.doFinal(plaintext)
    }

    /**
     * Descifra un bloque generado por [encrypt].
     *
     * @param data IV seguido del texto cifrado y su tag GCM.
     * @return bytes en claro.
     * @throws javax.crypto.AEADBadTagException si el bloque fue alterado o la
     * clave no corresponde.
     */
    fun decrypt(data: ByteArray): ByteArray {
        require(data.size >= IV_SIZE + TAG_BYTES) { "Bloque cifrado demasiado corto" }
        val iv = data.copyOfRange(0, IV_SIZE)
        val ciphertext = data.copyOfRange(IV_SIZE, data.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun loadOrCreateKey(): SecretKey = synchronized(lock) {
        if (keyFile.exists()) {
            val bytes = keyFile.readBytes()
            if (bytes.size == KEY_BYTES) {
                return SecretKeySpec(bytes, ALGORITHM)
            }
        }
        val generated = KeyGenerator.getInstance(ALGORITHM).run {
            init(KEY_BITS, secureRandom)
            generateKey()
        }
        keyFile.parentFile?.mkdirs()
        keyFile.writeBytes(generated.encoded)
        restrictPermissions(keyFile)
        generated
    }

    private fun restrictPermissions(file: File) {
        file.setReadable(false, false)
        file.setWritable(false, false)
        file.setReadable(true, true)
        file.setWritable(true, true)
    }

    private companion object {
        const val KEY_FILE_NAME = "screenloop.key"
        const val ALGORITHM = "AES"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val KEY_BYTES = KEY_BITS / 8
        const val IV_SIZE = 12
        const val TAG_BITS = 128
        const val TAG_BYTES = TAG_BITS / 8
        val secureRandom = SecureRandom()
    }
}
