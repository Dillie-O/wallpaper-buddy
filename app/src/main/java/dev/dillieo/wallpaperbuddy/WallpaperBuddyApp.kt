package dev.dillieo.wallpaperbuddy

import android.app.Application
import dev.dillieo.wallpaperbuddy.data.DiagnosticsLog
import dev.dillieo.wallpaperbuddy.data.FolderSyncRepository
import dev.dillieo.wallpaperbuddy.data.ImageRepository
import dev.dillieo.wallpaperbuddy.data.SettingsRepository
import dev.dillieo.wallpaperbuddy.data.db.WallpaperDatabase
import dev.dillieo.wallpaperbuddy.domain.WallpaperApplier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Simple manual dependency container — no DI framework needed at this size. */
class AppContainer(app: Application) {
    private val database by lazy { WallpaperDatabase.get(app) }
    val diagnosticsLog by lazy { DiagnosticsLog(app) }
    val settingsRepository by lazy { SettingsRepository(app) }
    val imageRepository by lazy { ImageRepository(app, database.wallpaperDao(), diagnosticsLog) }
    val folderSyncRepository by lazy { FolderSyncRepository(app, settingsRepository, imageRepository) }
    val wallpaperApplier by lazy {
        WallpaperApplier(app, diagnosticsLog) { id -> settingsRepository.setLastWallpaperId(id) }
    }
}

class WallpaperBuddyApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // A process start before an unexplained wallpaper change is a useful
        // correlation (reboot, or the system killing and restarting us). Written
        // off the main thread — this touches disk on every cold start.
        CoroutineScope(Dispatchers.IO).launch {
            container.diagnosticsLog.info(
                "App",
                "App process started (v${BuildConfig.VERSION_NAME})",
            )
        }
    }
}
