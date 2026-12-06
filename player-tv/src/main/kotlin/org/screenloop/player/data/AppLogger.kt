package org.screenloop.player.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persistent rotating logger and in-memory ring buffer so errors can be
 * inspected directly on the TV screen without ADB/Logcat.
 */
class AppLogger(private val logDir: File) {

    private val lock = Any()
    private val logFile = File(logDir, "screenloop.log")
    private val maxFileBytes = 512 * 1024L
    private val maxBufferLines = 200
    private val lines = ArrayDeque<String>(maxBufferLines)
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private val _recentLogs = MutableStateFlow<List<String>>(emptyList())
    val recentLogs: StateFlow<List<String>> = _recentLogs.asStateFlow()

    init {
        logDir.mkdirs()
        loadTailFromDisk()
    }

    fun info(tag: String, message: String) = append("INFO", tag, message)

    fun warn(tag: String, message: String) = append("WARN", tag, message)

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val full = if (throwable != null) {
            "$message: ${throwable.javaClass.simpleName}: ${throwable.message}"
        } else {
            message
        }
        append("ERROR", tag, full)
    }

    fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            error("CRASH", "Uncaught exception on ${thread.name}", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun clear() {
        synchronized(lock) {
            lines.clear()
            if (logFile.exists()) {
                logFile.writeText("")
            }
            _recentLogs.value = emptyList()
        }
    }

    private fun append(level: String, tag: String, message: String) {
        synchronized(lock) {
            val timestamp = timeFormat.format(Date())
            val line = "$timestamp [$level/$tag] $message"
            if (lines.size >= maxBufferLines) {
                lines.removeFirst()
            }
            lines.addLast(line)
            _recentLogs.value = lines.toList()

            runCatching {
                if (logFile.exists() && logFile.length() > maxFileBytes) {
                    val backup = File(logDir, "screenloop.log.1")
                    backup.delete()
                    logFile.renameTo(backup)
                }
                logFile.appendText("$line\n")
            }
        }
    }

    private fun loadTailFromDisk() {
        synchronized(lock) {
            if (!logFile.exists()) return
            runCatching {
                val diskLines = logFile.readLines().takeLast(maxBufferLines)
                lines.clear()
                lines.addAll(diskLines)
                _recentLogs.value = lines.toList()
            }
        }
    }
}
