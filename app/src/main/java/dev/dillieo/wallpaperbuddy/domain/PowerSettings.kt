package dev.dillieo.wallpaperbuddy.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Battery-optimization state for this app.
 *
 * Android defers background work to save power, and on-device diagnostics
 * showed rotation ticks running hours late and the process being killed
 * part-way through applying a wallpaper — which is what leaves the system
 * default on screen. Exempting the app removes that throttling. It does *not*
 * hold a wakelock or add work: the rotation is the same brief job either way,
 * it just gets to run on schedule.
 *
 * The exemption is only ever *requested* — the system prompts and the user
 * decides.
 */
object PowerSettings {

    fun isExemptFromBatteryOptimization(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Prompts the system's "allow this app to ignore battery optimization?"
     * dialog. Requires the REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission.
     */
    fun requestExemptionIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))

    /**
     * The full battery-optimization list, as a fallback for devices where the
     * direct prompt isn't available — the user finds the app themselves.
     */
    fun settingsListIntent(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
