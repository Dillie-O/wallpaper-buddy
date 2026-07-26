package dev.dillieo.wallpaperbuddy

import android.app.Application
import dev.dillieo.wallpaperbuddy.data.FolderSyncRepository
import dev.dillieo.wallpaperbuddy.data.ImageRepository
import dev.dillieo.wallpaperbuddy.data.SettingsRepository
import dev.dillieo.wallpaperbuddy.data.db.WallpaperDatabase
import dev.dillieo.wallpaperbuddy.domain.WallpaperApplier

/** Simple manual dependency container — no DI framework needed at this size. */
class AppContainer(app: Application) {
    private val database by lazy { WallpaperDatabase.get(app) }
    val settingsRepository by lazy { SettingsRepository(app) }
    val imageRepository by lazy { ImageRepository(app, database.wallpaperDao()) }
    val folderSyncRepository by lazy { FolderSyncRepository(app, settingsRepository, imageRepository) }
    val wallpaperApplier by lazy {
        WallpaperApplier(app) { id -> settingsRepository.setLastWallpaperId(id) }
    }
}

class WallpaperBuddyApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
