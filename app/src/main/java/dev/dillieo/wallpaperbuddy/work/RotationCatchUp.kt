package dev.dillieo.wallpaperbuddy.work

import android.content.Context
import dev.dillieo.wallpaperbuddy.AppContainer
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.domain.RotationDue

/**
 * Runs a rotation the system owed us but never got around to running.
 *
 * Android treats a periodic `WorkManager` interval as a *minimum*, not a
 * target, and once the app has gone untouched for a while App Standby will
 * defer the rotation job more or less indefinitely. Twelve days of device logs
 * against a configured 1-hour interval produced 50 rotations where ~294 were
 * due: a median gap of 1.9 hours, and two stalls of 4.7 and 2.4 days in which
 * the job sat `ENQUEUED` with its next-run time frozen in the past — deferred,
 * not cancelled. Every one of those stalls ended within two seconds of the app
 * process starting, because launching the app is what makes the system willing
 * to run the job again.
 *
 * That recovery was accidental. This makes it deliberate: opening the app or
 * rebooting the device asks whether a rotation is owed and, if so, runs one
 * straight away.
 *
 * What this does **not** do is fix the interval. Between launches the cadence is
 * still whatever App Standby allows. This only bounds how long a stall can go
 * unnoticed, so a wallpaper cannot sit unchanged for days while the app claims
 * to be rotating hourly. Holding a real interval needs an exact alarm.
 *
 * A catch-up doesn't re-anchor the periodic schedule, which means a rotation
 * the system was already about to deliver can land shortly after one of these —
 * two changes within a few minutes. That is deliberate: re-anchoring would
 * cancel and replace the schedule on every launch, which costs whatever standby
 * standing it has built up, to avoid an occasional early wallpaper change.
 */
object RotationCatchUp {

    /**
     * Checks whether a rotation is owed and enqueues one if it is.
     *
     * Never throws: the callers are a launch path and a boot broadcast, and
     * neither should be taken down by a diagnostic check.
     *
     * @param trigger what prompted the check, recorded in the log so a catch-up
     *   is distinguishable from a scheduled tick
     */
    suspend fun runIfOverdue(context: Context, trigger: String) {
        val app = context.applicationContext as? WallpaperBuddyApp ?: return
        val container = runCatching { app.container }.getOrNull() ?: return
        runCatching { check(container, context, trigger) }
            .onFailure { container.diagnosticsLog.error(TAG, "Catch-up check failed ($trigger)", it) }
    }

    private suspend fun check(container: AppContainer, context: Context, trigger: String) {
        val diagnostics = container.diagnosticsLog
        val settings = container.settingsRepository

        // Match the worker and the Application: load the stored verbosity first
        // so a quieter setting isn't briefly ignored, and never let an
        // unreadable preferences file fail the check.
        runCatching { diagnostics.setLevel(settings.currentLogLevel()) }

        val config = settings.currentRotationSettings()
        // The floor is what the system actually runs, so it's what "late" is
        // measured against — a configured interval below it never happens.
        val interval = config.intervalMinutes.coerceAtLeast(RotationScheduler.MIN_INTERVAL_MINUTES)
        val lastRotationAt = settings.getLastRotationAt()
        val now = System.currentTimeMillis()
        val sinceLast = lastRotationAt?.let { ((now - it).coerceAtLeast(0)) / 60_000 } ?: 0L

        // Rotation switched on with no schedule registered at all is the one
        // state nothing recovers from on its own: a deferred job still exists
        // and will eventually run, but an OEM force-stop drops the work
        // outright. Re-arm before deciding about this tick.
        if (config.enabled && !RotationScheduler.hasLiveWork(context)) {
            diagnostics.warn(TAG, "Rotation is on but nothing is scheduled — rescheduling ($trigger)")
            RotationScheduler.schedule(context, config.intervalMinutes)
        }

        when (RotationDue.decide(config.enabled, lastRotationAt, interval, now)) {
            RotationDue.Decision.DISABLED -> Unit

            RotationDue.Decision.NO_BASELINE -> {
                // First check after enabling rotation, or after upgrading from a
                // version that didn't record this. Start the clock rather than
                // rotate: an upgrade shouldn't change the wallpaper by itself,
                // and one interval from now the normal path takes over.
                settings.setLastRotationAt(now)
                diagnostics.info(TAG, "Catch-up baseline recorded ($trigger)")
            }

            RotationDue.Decision.NOT_DUE -> diagnostics.info(
                TAG,
                "Rotation on track, ${formatMinutes(sinceLast)} since the last one ($trigger)",
            )

            RotationDue.Decision.ROTATE -> {
                // Reported against the interval, not the grace period: "overdue
                // by 3h" should mean three hours past when it should have run.
                diagnostics.warn(
                    TAG,
                    "Rotation overdue by ${formatMinutes(sinceLast - interval)} " +
                        "(interval ${formatMinutes(interval)}) — catching up ($trigger)",
                )
                RotationScheduler.rotateNow(context)
            }
        }
    }

    private fun formatMinutes(minutes: Long): String {
        val hours = minutes / 60
        return if (hours > 0) "${hours}h ${minutes % 60}m" else "${minutes}m"
    }

    private const val TAG = "RotationCatchUp"
}
