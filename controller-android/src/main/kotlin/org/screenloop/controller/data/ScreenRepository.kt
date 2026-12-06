package org.screenloop.controller.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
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
 * Stores paired Fire TVs and their Bearer tokens locally on the controller phone.
 */
class ScreenRepository(baseDir: File) {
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
        return runCatching {
            ScreenLoopJson.instance
                .decodeFromString(SavedScreensDocument.serializer(), file.readText())
                .screens
        }.getOrDefault(emptyList())
    }

    private fun writeToDiskLocked(screens: List<SavedScreen>) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(
            ScreenLoopJson.instance.encodeToString(
                SavedScreensDocument.serializer(),
                SavedScreensDocument(screens),
            ),
        )
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
