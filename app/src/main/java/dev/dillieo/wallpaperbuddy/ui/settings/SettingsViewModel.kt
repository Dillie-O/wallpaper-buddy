package dev.dillieo.wallpaperbuddy.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.RotationOrder
import dev.dillieo.wallpaperbuddy.data.RotationPool
import dev.dillieo.wallpaperbuddy.data.RotationSettings
import dev.dillieo.wallpaperbuddy.data.WallpaperTarget
import dev.dillieo.wallpaperbuddy.domain.PowerSettings
import dev.dillieo.wallpaperbuddy.work.RotationScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as WallpaperBuddyApp).container
    private val settings = container.settingsRepository
    private val folderSync = container.folderSyncRepository

    val rotationSettings: StateFlow<RotationSettings?> = settings.rotationSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _syncFolderName = MutableStateFlow<String?>(null)
    val syncFolderName: StateFlow<String?> = _syncFolderName

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages

    /** True once Android has been asked to stop throttling this app's background work. */
    private val _batteryExempt = MutableStateFlow(false)
    val batteryExempt: StateFlow<Boolean> = _batteryExempt

    init {
        viewModelScope.launch { _syncFolderName.value = folderSync.folderName() }
        refreshBatteryExemption()
    }

    /** Re-read after returning from the system prompt, which reports no result. */
    fun refreshBatteryExemption() {
        _batteryExempt.value = PowerSettings.isExemptFromBatteryOptimization(getApplication())
    }

    /**
     * Intents for the exemption prompt, most direct first. The dedicated prompt
     * isn't guaranteed to exist on every device, so the plain settings list is
     * offered as a fallback rather than leaving the button doing nothing.
     */
    fun batteryExemptionIntents(): List<Intent> = listOf(
        PowerSettings.requestExemptionIntent(getApplication()),
        PowerSettings.settingsListIntent(),
    )

    fun reportBatteryPromptUnavailable() {
        viewModelScope.launch {
            _messages.emit("Couldn't open battery settings on this device")
        }
    }

    fun setRotationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.setRotationEnabled(enabled)
            if (enabled) {
                val interval = settings.currentRotationSettings().intervalMinutes
                RotationScheduler.schedule(getApplication(), interval)
            } else {
                RotationScheduler.cancel(getApplication())
            }
        }
    }

    fun setInterval(minutes: Long) {
        viewModelScope.launch {
            settings.setRotationIntervalMinutes(minutes)
            if (settings.currentRotationSettings().enabled) {
                RotationScheduler.schedule(getApplication(), minutes)
            }
        }
    }

    fun setTarget(target: WallpaperTarget) {
        viewModelScope.launch { settings.setRotationTarget(target) }
    }

    fun setPool(pool: RotationPool) {
        viewModelScope.launch { settings.setRotationPool(pool) }
    }

    fun setOrder(order: RotationOrder) {
        viewModelScope.launch { settings.setRotationOrder(order) }
    }

    fun rotateNow() {
        RotationScheduler.rotateNow(getApplication())
        viewModelScope.launch { _messages.emit("Rotating wallpaper…") }
    }

    fun setSyncFolder(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            folderSync.setFolder(uri)
            _syncFolderName.value = folderSync.folderName()
            syncNow()
        }
    }

    fun clearSyncFolder() {
        viewModelScope.launch {
            folderSync.clearFolder()
            _syncFolderName.value = null
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            when (val imported = folderSync.syncNow()) {
                null -> _messages.emit("Sync folder isn't accessible")
                0 -> _messages.emit("No new images found")
                else -> _messages.emit("Imported $imported new image${if (imported == 1) "" else "s"}")
            }
        }
    }
}
