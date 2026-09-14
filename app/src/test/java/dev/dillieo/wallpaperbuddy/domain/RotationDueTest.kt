package dev.dillieo.wallpaperbuddy.domain

import dev.dillieo.wallpaperbuddy.domain.RotationDue.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class RotationDueTest {

    /** Arbitrary fixed "now" so nothing here depends on the real clock. */
    private val now = 1_757_764_800_000L

    private val hourly = 60L

    /** WorkManager's periodic floor, and the shortest interval Settings offers. */
    private val floor = 15L

    private fun minutesAgo(minutes: Long) = now - minutes * 60_000

    private fun decide(
        enabled: Boolean = true,
        lastRotationAt: Long? = now,
        intervalMinutes: Long = hourly,
    ) = RotationDue.decide(enabled, lastRotationAt, intervalMinutes, now)

    @Test
    fun `disabled rotation is never owed a catch-up`() {
        // Wildly overdue, but the user turned rotation off.
        assertEquals(Decision.DISABLED, decide(enabled = false, lastRotationAt = minutesAgo(10_000)))
    }

    @Test
    fun `no recorded rotation yields no baseline`() {
        assertEquals(Decision.NO_BASELINE, decide(lastRotationAt = null))
    }

    @Test
    fun `timestamp in the future is treated as no baseline`() {
        // A backwards clock change would otherwise stall catch-up indefinitely.
        assertEquals(Decision.NO_BASELINE, decide(lastRotationAt = minutesAgo(-500)))
    }

    @Test
    fun `a rotation that just happened is not due`() {
        assertEquals(Decision.NOT_DUE, decide(lastRotationAt = minutesAgo(1)))
    }

    @Test
    fun `a rotation exactly at its interval is not yet owed`() {
        // Due, but not late — the scheduler is still allowed to deliver it.
        assertEquals(Decision.NOT_DUE, decide(lastRotationAt = minutesAgo(hourly)))
    }

    @Test
    fun `ordinary lateness within the grace period is not owed`() {
        // Healthy ticks in the device logs land 1-2 minutes late; catching up
        // here would race the scheduler and change the wallpaper twice.
        assertEquals(Decision.NOT_DUE, decide(lastRotationAt = minutesAgo(hourly + 2)))
    }

    @Test
    fun `interval plus grace is the boundary and counts as owed`() {
        val boundary = hourly + RotationDue.GRACE_MINUTES
        assertEquals(Decision.ROTATE, decide(lastRotationAt = minutesAgo(boundary)))
        // One millisecond short of the boundary must not trigger.
        assertEquals(
            Decision.NOT_DUE,
            RotationDue.decide(true, minutesAgo(boundary) + 1, hourly, now),
        )
    }

    @Test
    fun `the stalls from the device logs are caught`() {
        // The two multi-day gaps that prompted this: 4.7 days and 2.4 days.
        assertEquals(Decision.ROTATE, decide(lastRotationAt = minutesAgo(113 * 60)))
        assertEquals(Decision.ROTATE, decide(lastRotationAt = minutesAgo(58 * 60)))
        // And the everyday case: a 1.9h median gap against a 1h interval.
        assertEquals(Decision.ROTATE, decide(lastRotationAt = minutesAgo(114)))
    }

    @Test
    fun `the grace period stays flat at the shortest interval`() {
        // 15-minute interval: 20 minutes is owed, 19 is still within grace.
        assertEquals(Decision.ROTATE, decide(lastRotationAt = minutesAgo(20), intervalMinutes = floor))
        assertEquals(Decision.NOT_DUE, decide(lastRotationAt = minutesAgo(19), intervalMinutes = floor))
    }

    @Test
    fun `a daily interval is not owed after a few hours`() {
        val daily = 24 * 60L
        assertEquals(Decision.NOT_DUE, decide(lastRotationAt = minutesAgo(300), intervalMinutes = daily))
        assertEquals(
            Decision.ROTATE,
            decide(lastRotationAt = minutesAgo(daily + 60), intervalMinutes = daily),
        )
    }
}
