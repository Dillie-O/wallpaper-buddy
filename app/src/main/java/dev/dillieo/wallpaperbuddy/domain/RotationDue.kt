package dev.dillieo.wallpaperbuddy.domain

/**
 * Whether the system still owes us a rotation.
 *
 * Pure policy, deliberately free of Android types so the thresholds can be
 * tested directly. The plumbing that acts on the answer lives in
 * `work/RotationCatchUp.kt`, which is also where the background-deferral
 * problem this exists to bound is described.
 */
object RotationDue {

    /**
     * How late a rotation must be before it counts as owed.
     *
     * A healthy tick still lands a minute or two after its due time — the
     * device logs show on-time runs at 1h 00m to 1h 02m against a 1-hour
     * interval — and firing our own rotation for that ordinary lateness would
     * race the scheduler and change the wallpaper twice within a few minutes.
     * Five minutes clears that noise comfortably and is far below the hours and
     * days a catch-up exists to notice.
     *
     * Flat rather than proportional: it exists to absorb scheduler jitter,
     * which doesn't grow with the interval.
     */
    const val GRACE_MINUTES = 5L

    enum class Decision {
        /** Rotation is switched off, so nothing is owed. */
        DISABLED,

        /** No rotation on record, so there is no interval to measure from. */
        NO_BASELINE,

        /** The last rotation is recent enough that the schedule is on track. */
        NOT_DUE,

        /** Overdue by more than [GRACE_MINUTES]; a rotation should run now. */
        ROTATE,
    }

    /**
     * @param enabled whether scheduled rotation is switched on
     * @param lastRotationAt wall-clock time of the last rotation that actually
     *   applied a wallpaper, or null when none has been recorded
     * @param intervalMinutes the *effective* interval — already raised to
     *   WorkManager's floor by the caller, since that is the period the system
     *   really runs, not necessarily the one configured
     * @param now current wall-clock time
     */
    fun decide(
        enabled: Boolean,
        lastRotationAt: Long?,
        intervalMinutes: Long,
        now: Long,
    ): Decision {
        if (!enabled) return Decision.DISABLED
        if (lastRotationAt == null) return Decision.NO_BASELINE
        // A stamp in the future means the wall clock moved backwards (timezone
        // change, NTP correction, user edit) and the stored value can no longer
        // be measured against. Re-baseline instead of waiting out a bogus
        // interval that could be arbitrarily long.
        if (lastRotationAt > now) return Decision.NO_BASELINE
        val owedAfter = (intervalMinutes + GRACE_MINUTES) * 60_000
        return if (now - lastRotationAt >= owedAfter) Decision.ROTATE else Decision.NOT_DUE
    }
}
