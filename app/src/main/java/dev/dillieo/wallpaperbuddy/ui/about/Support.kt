package dev.dillieo.wallpaperbuddy.ui.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Optional support page. Nothing in the app depends on it or is gated by it. */
const val SUPPORT_URL = "https://ko-fi.com/dillieo"

/** Opens the Ko-fi page in the browser; does nothing if no browser is installed. */
fun openSupportPage(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_URL)))
    } catch (_: ActivityNotFoundException) {
        // No app can open web links; nothing useful to do.
    }
}
