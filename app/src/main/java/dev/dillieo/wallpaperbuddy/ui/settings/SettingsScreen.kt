package dev.dillieo.wallpaperbuddy.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.dillieo.wallpaperbuddy.data.RotationOrder
import dev.dillieo.wallpaperbuddy.data.RotationPool
import dev.dillieo.wallpaperbuddy.data.WallpaperTarget

private val intervalOptions = listOf(
    15L to "Every 15 minutes",
    30L to "Every 30 minutes",
    60L to "Every hour",
    180L to "Every 3 hours",
    360L to "Every 6 hours",
    720L to "Every 12 hours",
    1440L to "Once a day",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val rotation by viewModel.rotationSettings.collectAsState()
    val syncFolderName by viewModel.syncFolderName.collectAsState()
    val batteryExempt by viewModel.batteryExempt.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val pickFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> viewModel.setSyncFolder(uri) }

    // The system prompt reports no result of its own, so re-read the state on
    // return rather than assuming the user granted it.
    val launchExemption = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshBatteryExemption() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rotation & sync") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val settings = rotation
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (settings == null) return@Column

            Text("Automatic rotation", style = MaterialTheme.typography.titleMedium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Rotate wallpaper on a schedule")
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = { viewModel.setRotationEnabled(it) },
                )
            }

            IntervalPicker(
                currentMinutes = settings.intervalMinutes,
                onIntervalChosen = { viewModel.setInterval(it) },
            )

            Text("Apply to", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.target == WallpaperTarget.BOTH,
                    onClick = { viewModel.setTarget(WallpaperTarget.BOTH) },
                    label = { Text("Home + lock") },
                )
                FilterChip(
                    selected = settings.target == WallpaperTarget.HOME,
                    onClick = { viewModel.setTarget(WallpaperTarget.HOME) },
                    label = { Text("Home") },
                )
                FilterChip(
                    selected = settings.target == WallpaperTarget.LOCK,
                    onClick = { viewModel.setTarget(WallpaperTarget.LOCK) },
                    label = { Text("Lock") },
                )
            }

            Text("Pick from", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.pool == RotationPool.ALL,
                    onClick = { viewModel.setPool(RotationPool.ALL) },
                    label = { Text("All wallpapers") },
                )
                FilterChip(
                    selected = settings.pool == RotationPool.FAVORITES,
                    onClick = { viewModel.setPool(RotationPool.FAVORITES) },
                    label = { Text("Favorites only") },
                )
            }

            Text("Order", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.order == RotationOrder.SHUFFLE,
                    onClick = { viewModel.setOrder(RotationOrder.SHUFFLE) },
                    label = { Text("Shuffle") },
                )
                FilterChip(
                    selected = settings.order == RotationOrder.SEQUENTIAL,
                    onClick = { viewModel.setOrder(RotationOrder.SEQUENTIAL) },
                    label = { Text("In order") },
                )
            }

            Button(onClick = { viewModel.rotateNow() }, modifier = Modifier.fillMaxWidth()) {
                Text("Next wallpaper now")
            }

            Text(
                "Android limits background schedules to a 15-minute minimum, and may " +
                    "delay a rotation to save battery. Opening the app or restarting " +
                    "the device runs any rotation that was postponed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            BatteryOptimizationSection(
                exempt = batteryExempt,
                onRequestExemption = {
                    // Try the direct prompt, then the settings list — not every
                    // device offers the dedicated dialog.
                    val launched = viewModel.batteryExemptionIntents().any { intent ->
                        runCatching { launchExemption.launch(intent) }.isSuccess
                    }
                    if (!launched) {
                        viewModel.reportBatteryPromptUnavailable()
                    }
                },
            )

            HorizontalDivider()

            Text("Folder sync", style = MaterialTheme.typography.titleMedium)
            Text(
                "Watch a folder on this device and automatically import new images " +
                    "into your library (checked on demand, and after each rotation — " +
                    "new images join the pool from the next rotation on).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Current folder: ${syncFolderName ?: "none"}")

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickFolder.launch(null) }) {
                    Text(if (syncFolderName == null) "Choose folder" else "Change folder")
                }
                if (syncFolderName != null) {
                    OutlinedButton(onClick = { viewModel.syncNow() }) { Text("Sync now") }
                    OutlinedButton(onClick = { viewModel.clearSyncFolder() }) { Text("Stop watching") }
                }
            }

            HorizontalDivider()

            Text("Diagnostics", style = MaterialTheme.typography.titleMedium)
            Text(
                "The app records what it does when applying and rotating wallpapers. " +
                    "If a wallpaper change goes wrong, open this and share the log.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onOpenDiagnostics) { Text("View activity log") }
        }
    }
}

@Composable
private fun BatteryOptimizationSection(
    exempt: Boolean,
    onRequestExemption: () -> Unit,
) {
    Text("Background reliability", style = MaterialTheme.typography.titleMedium)
    if (exempt) {
        Text(
            "This app is exempt from battery optimization, so scheduled rotations " +
                "run on time.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Text(
            "Android is currently free to postpone this app's background work — " +
                "rotations can run hours late, and a rotation interrupted part-way " +
                "through can leave the default wallpaper on screen. Exempting the app " +
                "lets the same brief job run on schedule; it doesn't keep the device " +
                "awake or do any extra work.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onRequestExemption) {
            Text("Allow rotation to run on time")
        }
        Text(
            "Some devices also have their own background-app limits in the system " +
                "battery settings, separate from this.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun IntervalPicker(
    currentMinutes: Long,
    onIntervalChosen: (Long) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = intervalOptions.firstOrNull { it.first == currentMinutes }?.second
        ?: "Every $currentMinutes minutes"

    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("Interval: $currentLabel")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            intervalOptions.forEach { (minutes, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onIntervalChosen(minutes)
                        expanded = false
                    },
                )
            }
        }
    }
}
