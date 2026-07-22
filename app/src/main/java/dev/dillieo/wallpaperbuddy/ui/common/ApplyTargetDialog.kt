package dev.dillieo.wallpaperbuddy.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.dillieo.wallpaperbuddy.data.WallpaperTarget

/** Lets the user pick where a wallpaper should be applied: home, lock, or both. */
@Composable
fun ApplyTargetDialog(
    title: String,
    onDismiss: () -> Unit,
    onTargetChosen: (WallpaperTarget) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onTargetChosen(WallpaperTarget.BOTH) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Home + lock screen") }
                Button(
                    onClick = { onTargetChosen(WallpaperTarget.HOME) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Home screen only") }
                Button(
                    onClick = { onTargetChosen(WallpaperTarget.LOCK) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Lock screen only") }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
