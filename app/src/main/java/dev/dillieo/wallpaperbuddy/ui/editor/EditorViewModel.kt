package dev.dillieo.wallpaperbuddy.ui.editor

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.WallpaperTarget
import dev.dillieo.wallpaperbuddy.data.db.WallpaperEntity
import dev.dillieo.wallpaperbuddy.domain.NormalizedRect
import dev.dillieo.wallpaperbuddy.domain.ScreenInfo
import dev.dillieo.wallpaperbuddy.domain.ScreenSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as WallpaperBuddyApp).container
    private val images = container.imageRepository
    private val applier = container.wallpaperApplier

    private val _wallpaper = MutableStateFlow<WallpaperEntity?>(null)
    val wallpaper: StateFlow<WallpaperEntity?> = _wallpaper

    private val _displayBitmap = MutableStateFlow<ImageBitmap?>(null)
    val displayBitmap: StateFlow<ImageBitmap?> = _displayBitmap

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages

    val screenSize: ScreenSize = ScreenInfo.portraitSize(application)

    fun load(id: Long) {
        if (_wallpaper.value?.id == id) return
        viewModelScope.launch {
            val entity = images.getById(id) ?: return@launch
            _wallpaper.value = entity
            _displayBitmap.value = withContext(Dispatchers.IO) { decodeForDisplay(entity) }
        }
    }

    /** Downsampled decode for on-screen editing; the full image is only used when applying. */
    private fun decodeForDisplay(entity: WallpaperEntity): ImageBitmap? {
        val file = images.fileFor(entity)
        val maxDim = 2048
        var sample = 1
        while (entity.width / (sample * 2) >= maxDim || entity.height / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
    }

    fun saveCrop(crop: NormalizedRect) {
        val entity = _wallpaper.value ?: return
        viewModelScope.launch {
            images.saveCrop(entity.id, crop.left, crop.top, crop.right, crop.bottom)
            _wallpaper.value = entity.copy(
                cropLeft = crop.left,
                cropTop = crop.top,
                cropRight = crop.right,
                cropBottom = crop.bottom,
            )
            _messages.emit("Crop saved — rotation will use it too")
        }
    }

    fun clearCrop() {
        val entity = _wallpaper.value ?: return
        viewModelScope.launch {
            images.clearCrop(entity.id)
            _wallpaper.value = entity.copy(
                cropLeft = null, cropTop = null, cropRight = null, cropBottom = null,
            )
        }
    }

    fun apply(crop: NormalizedRect, target: WallpaperTarget) {
        val entity = _wallpaper.value ?: return
        viewModelScope.launch {
            val ok = applier.apply(images.fileFor(entity), crop, target)
            if (ok) {
                images.markApplied(entity.id)
                _messages.emit("Wallpaper applied")
            } else {
                _messages.emit("Couldn't apply wallpaper")
            }
        }
    }
}
