package dev.dillieo.wallpaperbuddy

import android.app.Application
import android.os.SystemClock
import dev.dillieo.wallpaperbuddy.data.DiagnosticsLog
import dev.dillieo.wallpaperbuddy.data.FolderSyncRepository
import dev.dillieo.wallpaperbuddy.data.ImageRepository
import dev.dillieo.wallpaperbuddy.data.SettingsRepository
import dev.dillieo.wallpaperbuddy.data.db.WallpaperDatabase
import dev.dillieo.wallpaperbuddy.domain.PowerSettings
import dev.dillieo.wallpaperbuddy.domain.WallpaperApplier
import dev.dillieo.wallpaperbuddy.work.RotationScheduler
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
            // Diagnostics must never take the app down. This scope has no
            // exception handler, so an unreadable preferences file would
            // otherwise crash every process start — including the ones
            // WorkManager spawns to rotate, which is the last thing a
            // reliability feature should break.
            runCatching { logStartupState() }
        }
    }

    private suspend fun logStartupState() {
        // Apply the stored verbosity before the first entry, so a quieter
        // setting isn't briefly ignored at every process start.
        container.diagnosticsLog.setLevel(container.settingsRepository.currentLogLevel())
        container.diagnosticsLog.info(
            "App",
            "App process started (v${BuildConfig.VERSION_NAME}), " +
                "device booted ${formatUptime(SystemClock.elapsedRealtime())} ago, " +
                // Recorded so a later log shows whether the exemption was in
                // effect, making its impact on rotation timing measurable.
                "batteryExempt=${PowerSettings.isExemptFromBatteryOptimization(this)}",
        )
        // Recorded here because this is the moment that matters: opening the
        // app after noticing a missed rotation, when we want to know what the
        // system thought was scheduled *before* launching reset anything.
        container.diagnosticsLog.info(
            "App",
            "Rotation schedule: ${RotationScheduler.describeSchedule(this)}",
        )
    }

    /**
     * Time since boot, so a process start that follows a *reboot* is
     * distinguishable from one where the system merely killed and restarted us.
     * A small value here next to an unexplained wallpaper change points at the
     * reboot rather than at anything the app did.
     */
    private fun formatUptime(millis: Long): String {
        val minutes = millis / 60_000
        val hours = minutes / 60
        return if (hours > 0) "${hours}h ${minutes % 60}m" else "${minutes}m"
    }
}
