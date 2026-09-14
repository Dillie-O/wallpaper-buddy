package dev.dillieo.wallpaperbuddy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.dillieo.wallpaperbuddy.ui.about.AboutScreen
import dev.dillieo.wallpaperbuddy.ui.diagnostics.DiagnosticsScreen
import dev.dillieo.wallpaperbuddy.ui.editor.EditorScreen
import dev.dillieo.wallpaperbuddy.ui.library.LibraryScreen
import dev.dillieo.wallpaperbuddy.ui.settings.SettingsScreen
import dev.dillieo.wallpaperbuddy.ui.splash.SplashScreen
import dev.dillieo.wallpaperbuddy.ui.theme.WallpaperBuddyTheme
import dev.dillieo.wallpaperbuddy.work.RotationCatchUp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WallpaperBuddyTheme {
                WallpaperBuddyNavHost()
            }
        }
    }

    /**
     * Opening the app is the moment Android becomes willing to run background
     * work it had been deferring, which makes it the moment to collect any
     * rotation the system owes us. See [RotationCatchUp].
     *
     * Hooked here rather than in `WallpaperBuddyApp.onCreate` deliberately: the
     * rotation worker cold-starts the app process itself, so a process-start
     * hook would fire a catch-up alongside almost every scheduled tick. This
     * activity starting means a *person* opened the app.
     *
     * `onStart` rather than `onCreate` so returning to a long-idle app counts
     * too, and on the IO dispatcher because the diagnostics log writes to disk.
     * Cheap when nothing is owed — two preference reads and a log line.
     */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch(Dispatchers.IO) {
            RotationCatchUp.runIfOverdue(applicationContext, trigger = "app opened")
        }
    }
}

@Composable
private fun WallpaperBuddyNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "splash") {
        composable("splash") {
            SplashScreen(
                onFinished = {
                    navController.navigate("library") {
                        popUpTo("splash") { inclusive = true }
                    }
                },
            )
        }
        composable("library") {
            LibraryScreen(
                onOpenEditor = { id -> navController.navigate("editor/$id") },
                onOpenSettings = { navController.navigate("settings") },
                onOpenAbout = { navController.navigate("about") },
            )
        }
        composable(
            route = "editor/{wallpaperId}",
            arguments = listOf(navArgument("wallpaperId") { type = NavType.LongType }),
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getLong("wallpaperId") ?: return@composable
            EditorScreen(
                wallpaperId = id,
                onBack = { navController.popBackStack() },
            )
        }
        composable("settings") {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenDiagnostics = { navController.navigate("diagnostics") },
            )
        }
        composable("diagnostics") {
            DiagnosticsScreen(onBack = { navController.popBackStack() })
        }
        composable("about") {
            AboutScreen(onBack = { navController.popBackStack() })
        }
    }
}
