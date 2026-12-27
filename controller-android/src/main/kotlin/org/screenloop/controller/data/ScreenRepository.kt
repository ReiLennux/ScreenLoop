package org.screenloop.controller.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.screenloop.shared.CryptoManager
import org.screenloop.shared.ScreenLoopJson
import java.io.File

@Serializable
data class SavedScreen(
    val deviceId: String,
    val name: String,
    val host: String,
    val port: Int,
    val token: String,
    val lastConnectedEpochMs: Long = System.currentTimeMillis(),
)

@Serializable
private data class SavedScreensDocument(
    val screens: List<SavedScreen> = emptyList(),
)

/**
 * Stores paired Android TVs and their Bearer tokens locally on the controller phone.
 *
 * The JSON file is stored encrypted with AES-GCM so Bearer tokens are not kept
 * in plaintext on disk. Existing plaintext files are migrated on first load.
 */
class ScreenRepository(
    baseDir: File,
    private val crypto: CryptoManager = CryptoManager(baseDir),
) {
    private val lock = Any()
    private val file = File(baseDir, "screens.json")

    private val _screens = MutableStateFlow<List<SavedScreen>>(emptyList())
    val screens: StateFlow<List<SavedScreen>> = _screens.asStateFlow()

    init {
        baseDir.mkdirs()
        _screens.value = loadFromDisk()
    }

    fun getScreen(deviceId: String): SavedScreen? = synchronized(lock) {
        _screens.value.find { it.deviceId == deviceId }
    }

    fun upsertScreen(screen: SavedScreen) {
        synchronized(lock) {
            val updated = _screens.value.filterNot { it.deviceId == screen.deviceId } + screen
            writeToDiskLocked(updated)
            _screens.value = updated
        }
    }

    fun removeScreen(deviceId: String) {
        synchronized(lock) {
            val updated = _screens.value.filterNot { it.deviceId == deviceId }
            writeToDiskLocked(updated)
            _screens.value = updated
        }
    }

    private fun loadFromDisk(): List<SavedScreen> {
        if (!file.exists()) return emptyList()
        val raw = file.readBytes()

        val decrypted = runCatching { crypto.decrypt(raw).decodeToString() }.getOrNull()
        if (decrypted != null) {
            return runCatching { decode(decrypted) }.getOrDefault(emptyList())
        }

        // Archivo legado en texto plano: se lee una vez y se regraba cifrado.
        val legacy = runCatching { decode(raw.decodeToString()) }.getOrNull() ?: return emptyList()
        synchronized(lock) { writeToDiskLocked(legacy) }
        return legacy
    }

    private fun decode(json: String): List<SavedScreen> =
        ScreenLoopJson.instance
            .decodeFromString(SavedScreensDocument.serializer(), json)
            .screens

    private fun writeToDiskLocked(screens: List<SavedScreen>) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        val plaintext = ScreenLoopJson.instance.encodeToString(
            SavedScreensDocument.serializer(),
            SavedScreensDocument(screens),
        )
        tmp.writeBytes(crypto.encrypt(plaintext.encodeToByteArray()))
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
