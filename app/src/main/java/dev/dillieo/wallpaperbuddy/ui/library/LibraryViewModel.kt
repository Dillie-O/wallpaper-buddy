package dev.dillieo.wallpaperbuddy.ui.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.WallpaperTarget
import dev.dillieo.wallpaperbuddy.data.db.WallpaperEntity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as WallpaperBuddyApp).container
    private val images = container.imageRepository
    private val applier = container.wallpaperApplier

    val wallpapers: StateFlow<List<WallpaperEntity>> = images.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages

    fun fileFor(entity: WallpaperEntity): File = images.fileFor(entity)

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val count = images.importUris(uris)
            _messages.emit(
                if (count > 0) "Imported $count image${if (count == 1) "" else "s"}"
                else "Couldn't import those images"
            )
        }
    }

    fun toggleFavorite(entity: WallpaperEntity) {
        viewModelScope.launch { images.setFavorite(entity.id, !entity.favorite) }
    }

    fun delete(entity: WallpaperEntity) {
        viewModelScope.launch {
            images.delete(entity)
            _messages.emit("Deleted ${entity.displayName}")
        }
    }

    /** Quick apply: saved crop if present, otherwise auto-fit center crop. */
    fun apply(entity: WallpaperEntity, target: WallpaperTarget) {
        viewModelScope.launch {
            val ok = applier.apply(images.fileFor(entity), entity.savedCrop, target)
            if (ok) {
                images.markApplied(entity.id)
                _messages.emit("Wallpaper applied")
            } else {
                _messages.emit("Couldn't apply wallpaper")
            }
        }
    }
}
