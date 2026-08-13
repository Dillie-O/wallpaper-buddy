package dev.dillieo.wallpaperbuddy.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * How much [DiagnosticsLog] records. Declared quietest-first: each level also
 * records everything above it, so [INFO] keeps all three.
 *
 * [DEFAULT] is [WARN] rather than [ERROR] deliberately. Nothing in this app
 * logs at ERROR during normal operation — a week of real device logs contained
 * none at all — so errors-only would be an empty file. WARN is the quietest
 * setting that still records anything, and [INFO] is what captures the full
 * rotation timeline needed to spot a tick that started and never finished.
 */
enum class LogLevel(val label: String, val description: String) {
    ERROR("Errors", "Failures only"),
    WARN("Warnings", "Failures and anomalies"),
    INFO("Everything", "Full rotation timeline"),
    ;

    companion object {
        val DEFAULT = WARN
    }
}

/**
 * Append-only diagnostic log persisted to app storage.
 *
 * Rotation runs in the background while the app is closed and the screen is
 * off, so a failure there leaves nothing to inspect afterwards — `adb logcat`
 * only helps if you happen to be attached at the moment it happens. This keeps
 * a durable record that survives process death and reboots, readable from
 * Settings and shareable as a text file.
 *
 * Entries that pass the current [LogLevel] are mirrored to logcat as well, so
 * `adb logcat` and the in-app log always agree — the level means one thing
 * rather than filtering the two sinks differently. Turn it up to [LogLevel.INFO]
 * before chasing anything intermittent. Writes are synchronized because rotation
 * ticks, folder sync, and the UI can all append concurrently.
 */
class DiagnosticsLog(private val context: Context) {

    private val logDir: File
        get() = File(context.filesDir, LOG_DIR).apply { mkdirs() }

    /** Shared with the FileProvider entry in the manifest (`res/xml/file_paths.xml`). */
    val logFile: File
        get() = File(logDir, FILE_NAME)

    // SimpleDateFormat is not thread-safe; only touched inside the write lock.
    private val timestamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    /**
     * Entries at this verbosity and quieter are recorded; noisier ones are
     * dropped. Held in memory because logging happens on background threads
     * that can't wait on a DataStore read — callers load the stored preference
     * and push it in via [setLevel] before their first entry.
     */
    @Volatile
    private var level: LogLevel = LogLevel.DEFAULT

    fun setLevel(level: LogLevel) {
        this.level = level
    }

    fun info(tag: String, message: String) = write(LogLevel.INFO, tag, message, null)

    fun warn(tag: String, message: String) = write(LogLevel.WARN, tag, message, null)

    fun error(tag: String, message: String, error: Throwable? = null) =
        write(LogLevel.ERROR, tag, message, error)

    private fun write(entry: LogLevel, tag: String, message: String, error: Throwable?) {
        if (entry.ordinal > level.ordinal) return
        when (entry) {
            LogLevel.ERROR -> Log.e(tag, message, error)
            LogLevel.WARN -> Log.w(tag, message)
            LogLevel.INFO -> Log.i(tag, message)
        }
        synchronized(this) {
            // Never let a logging failure take down the operation being logged.
            runCatching {
                val line = buildString {
                    append(timestamp.format(Date()))
                    append("  ").append(entry.name.padEnd(5))
                    append("  ").append(tag)
                    append("  ").append(message)
                    if (error != null) append(" — ").append(error)
                    append('\n')
                }
                logFile.appendText(line)
                trimIfOversized()
            }
        }
    }

    /** Keeps the file bounded; oldest entries are dropped first. */
    private fun trimIfOversized() {
        if (logFile.length() <= MAX_BYTES) return
        val kept = logFile.readLines().takeLast(KEEP_LINES)
        logFile.writeText(kept.joinToString(separator = "\n", postfix = "\n"))
    }

    /** Whole log, newest last. Empty string when nothing has been recorded yet. */
    suspend fun read(): String = withContext(Dispatchers.IO) {
        synchronized(this@DiagnosticsLog) {
            runCatching { if (logFile.exists()) logFile.readText() else "" }.getOrDefault("")
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        synchronized(this@DiagnosticsLog) {
            runCatching { logFile.delete() }
            Unit
        }
    }

    private companion object {
        const val LOG_DIR = "logs"

        /** `.txt` so viewers and cloud storage open it as plain text. */
        const val FILE_NAME = "wallpaper-buddy-log.txt"
        const val MAX_BYTES = 128L * 1024
        const val KEEP_LINES = 500
    }
}
