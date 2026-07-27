package dev.dillieo.wallpaperbuddy.ui.diagnostics

import android.app.Application
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class DiagnosticsViewModel(application: Application) : AndroidViewModel(application) {

    private val diagnostics = (application as WallpaperBuddyApp).container.diagnosticsLog

    private val _log = MutableStateFlow<String?>(null)
    val log: StateFlow<String?> = _log

    init {
        refresh()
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
