package dev.dillieo.wallpaperbuddy.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object RotationScheduler {

    private const val PERIODIC_WORK_NAME = "wallpaper-rotation"

    /** WorkManager's floor for periodic work; shorter intervals are silently raised. */
    const val MIN_INTERVAL_MINUTES = 15L

    fun schedule(context: Context, intervalMinutes: Long) {
        val request = PeriodicWorkRequestBuilder<RotationWorker>(
            intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES),
            TimeUnit.MINUTES,
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
    }

    /** "Next wallpaper now" — run a single rotation tick immediately. */
    fun rotateNow(context: Context) {
        WorkManager.getInstance(context)
            .enqueue(OneTimeWorkRequestBuilder<RotationWorker>().build())
    }

    /**
     * Whether a live (unfinished) periodic rotation spec exists.
     *
     * This is the structured half of what [describeSchedule] reports in prose:
     * it separates work the system is merely deferring — still enqueued, just
     * not running — from work that was dropped outright, which is what an OEM
     * force-stop does and which nothing recovers from on its own.
     *
     * Errs towards true. If WorkManager can't be queried we assume the schedule
     * is intact, because re-enqueueing on a failed read would cancel and
     * replace a perfectly good schedule on a guess.
     */
    suspend fun hasLiveWork(context: Context): Boolean = runCatching {
        WorkManager.getInstance(context)
            .getWorkInfosForUniqueWorkFlow(PERIODIC_WORK_NAME)
            .first()
            .any { !it.state.isFinished }
    }.getOrElse { true }

    /**
     * WorkManager's own view of the rotation schedule, for diagnostics: whether
     * the work is still enqueued and when the system next intends to run it.
     *
     * This is the only window into the failure mode where a tick never runs at
     * all — no process start, no worker, yet the attempt count advances. It
     * distinguishes work the system is merely deferring (still ENQUEUED, with a
     * next-run time that keeps sliding) from work that was dropped outright,
     * which is what an OEM force-stop does until the app is launched again.
     */
    suspend fun describeSchedule(context: Context): String = runCatching {
        val infos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWorkFlow(PERIODIC_WORK_NAME)
            .first()
        // Prefer a live spec: WorkManager retains finished ones under the same
        // unique name, and reporting a leftover CANCELLED entry would suggest
        // rotation is dead when it is actually scheduled — precisely the wrong
        // conclusion this diagnostic exists to rule out.
        val info = infos.firstOrNull { !it.state.isFinished }
            ?: infos.firstOrNull()
            ?: return@runCatching "no rotation work scheduled"

        val next = info.nextScheduleTimeMillis
        val nextText = if (next == Long.MAX_VALUE) {
            "none"
        } else {
            val clock = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(next))
            "$clock (${formatDelta(next - System.currentTimeMillis())})"
        }
        "state=${info.state}, attemptsSoFar=${info.runAttemptCount}, nextRun=$nextText"
    }.getOrElse { "unavailable (${it.javaClass.simpleName})" }

    /** Signed duration; a next-run time in the past means the system is overdue. */
    private fun formatDelta(millis: Long): String {
        val minutes = abs(millis) / 60_000
        val hours = minutes / 60
        val text = if (hours > 0) "${hours}h ${minutes % 60}m" else "${minutes}m"
        return if (millis < 0) "overdue by $text" else "in $text"
    }
}
