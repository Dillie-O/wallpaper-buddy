package dev.dillieo.wallpaperbuddy.ui.diagnostics

import android.app.Application
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.LogLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DiagnosticsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as WallpaperBuddyApp).container
    private val diagnostics = container.diagnosticsLog
    private val settings = container.settingsRepository

    private val _log = MutableStateFlow<String?>(null)
    val log: StateFlow<String?> = _log

    val logLevel: StateFlow<LogLevel> = settings.logLevel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogLevel.DEFAULT)

    init {
        refresh()
    }

    fun setLogLevel(level: LogLevel) {
        viewModelScope.launch {
            settings.setLogLevel(level)
            // Push straight into the logger too: this process is already running
            // and shouldn't wait for a restart to honor the new setting.
            diagnostics.setLevel(level)
        }
    }

    fun refresh() {
        viewModelScope.launch { _log.value = diagnostics.read() }
    }

    fun clear() {
        viewModelScope.launch {
            diagnostics.clear()
            _log.value = ""
        }
    }

    /**
     * A share intent for the log file, or null when there's nothing recorded yet.
     * Uses a FileProvider URI so the receiving app (Drive, mail, …) can read it.
     */
    fun shareIntent(): Intent? {
        val app = getApplication<Application>()
        val file = diagnostics.logFile
        if (!file.exists() || file.length() == 0L) return null
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Wallpaper Buddy diagnostics")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
