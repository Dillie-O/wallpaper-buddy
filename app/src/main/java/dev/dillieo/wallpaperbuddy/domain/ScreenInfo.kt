package dev.dillieo.wallpaperbuddy.domain

import android.content.Context
import android.graphics.Point
import android.os.Build
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.min

data class ScreenSize(val width: Int, val height: Int)

/**
 * Reads the device's real display resolution at runtime — nothing is
 * hard-coded, so any tablet or phone gets a correctly sized wallpaper frame.
 */
object ScreenInfo {

    /**
     * The display's native resolution in portrait orientation (width <= height).
     * Android stores wallpapers portrait-oriented; launchers handle rotation.
     */
    fun portraitSize(context: Context): ScreenSize {
        val wm = context.getSystemService(WindowManager::class.java)
        val (w, h) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val point = Point().also { wm.defaultDisplay.getRealSize(it) }
            point.x to point.y
        }
        return ScreenSize(min(w, h), max(w, h))
    }
}
