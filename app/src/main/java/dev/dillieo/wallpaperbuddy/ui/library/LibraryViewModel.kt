package dev.dillieo.wallpaperbuddy.ui.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.ImportSummary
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
    private val folderSync = container.folderSyncRepository

    val wallpapers: StateFlow<List<WallpaperEntity>> = images.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages

    init {
        // Chip away at suggested-crop backfill for pre-existing images whenever
        // the library is opened, so rotation and quick-apply get content-aware
        // framing without waiting on rotation ticks. Bounded and self-limiting.
        viewModelScope.launch { images.ensureSuggestedCrops() }
    }

    fun fileFor(entity: WallpaperEntity): File = images.fileFor(entity)

    /** True when this build ships sample wallpapers to try. */
    val hasSamples: Boolean = images.sampleAssetNames().isNotEmpty()

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch { report(images.importUris(uris)) }
    }

    /** Add the bundled sample wallpapers to the library. */
    fun importSamples() {
        viewModelScope.launch { report(images.importSamples()) }
    }

    private suspend fun report(summary: ImportSummary) {
        val parts = buildList {
            if (summary.imported > 0) {
                add("Imported ${summary.imported} image${if (summary.imported == 1) "" else "s"}")
            }
            if (summary.duplicates > 0) {
                add("skipped ${summary.duplicates} duplicate${if (summary.duplicates == 1) "" else "s"}")
            }
            if (summary.failed > 0) add("${summary.failed} failed")
        }
        _messages.emit(
            if (parts.isEmpty()) "Couldn't import those images"
            else parts.joinToString(", ")
        )
    }

    /** Start watching a folder and pull its images in right away. */
    fun watchFolder(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            folderSync.setFolder(uri)
            when (val imported = folderSync.syncNow()) {
                null -> _messages.emit("Couldn't read that folder")
                0 -> _messages.emit("Watching folder — no images in it yet")
                else -> _messages.emit(
                    "Watching folder — imported $imported image${if (imported == 1) "" else "s"}"
                )
            }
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

    fun deleteAll(ids: Set<Long>) {
        viewModelScope.launch {
            val targets = wallpapers.value.filter { it.id in ids }
            targets.forEach { images.delete(it) }
            _messages.emit("Deleted ${targets.size} image${if (targets.size == 1) "" else "s"}")
        }
    }

    /** Quick apply: saved crop if present, otherwise auto-fit center crop. */
    fun apply(entity: WallpaperEntity, target: WallpaperTarget) {
        viewModelScope.launch {
            val ok = applier.apply(images.fileFor(entity), entity.effectiveCrop, target).succeeded
            if (ok) {
                images.markApplied(entity.id)
                _messages.emit("Wallpaper applied")
            } else {
                _messages.emit("Couldn't apply wallpaper")
            }
        }
    }
}
