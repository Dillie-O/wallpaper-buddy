package dev.dillieo.wallpaperbuddy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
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
