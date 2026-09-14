package dev.dillieo.wallpaperbuddy.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Runs the rotation catch-up check once the device has finished booting.
 *
 * Not about re-registering the job — WorkManager restores its own periodic
 * schedule on boot. This is about the rotation that came due while the device
 * was off: without it the first post-boot rotation waits out a fresh full
 * interval, so a tablet switched off overnight comes back showing the same
 * wallpaper it went to sleep with.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Only BOOT_COMPLETED is registered, but a receiver shouldn't trust the
        // intent it's handed.
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // The check reads DataStore and writes the log, so it can't finish
        // inside onReceive. goAsync keeps the receiver alive until it does;
        // RotationCatchUp.runIfOverdue never throws, and finish() is in a
        // finally regardless — failing to call it would be reported as a
        // receiver leak.
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                RotationCatchUp.runIfOverdue(context.applicationContext, trigger = "device booted")
            } finally {
                // This scope has no exception handler, so anything escaping here
                // would crash the app during boot.
                runCatching { pending.finish() }
            }
        }
    }
}
