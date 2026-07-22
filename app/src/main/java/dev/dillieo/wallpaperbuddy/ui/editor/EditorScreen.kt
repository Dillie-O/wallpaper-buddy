package dev.dillieo.wallpaperbuddy.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.dillieo.wallpaperbuddy.domain.CropCalculator
import dev.dillieo.wallpaperbuddy.ui.common.ApplyTargetDialog
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-screen crop editor: the frame overlay has the device screen's aspect
 * ratio; pinch to scale and drag to shift the image under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    wallpaperId: Long,
    onBack: () -> Unit,
    viewModel: EditorViewModel = viewModel(),
) {
    LaunchedEffect(wallpaperId) { viewModel.load(wallpaperId) }

    val wallpaper by viewModel.wallpaper.collectAsState()
    val bitmap by viewModel.displayBitmap.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showApplyDialog by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    // Transform state, in canvas pixels (see EditorMath for the model).
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var initializedForId by remember { mutableStateOf<Long?>(null) }
    var currentFrame by remember { mutableStateOf<FrameGeometry?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val entity = wallpaper
    val imageW = entity?.width?.toFloat() ?: 0f
    val imageH = entity?.height?.toFloat() ?: 0f

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        entity?.displayName ?: "Crop",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                val canvasW = constraints.maxWidth.toFloat()
                val canvasH = constraints.maxHeight.toFloat()
                val framePadding = with(androidx.compose.ui.platform.LocalDensity.current) { 20.dp.toPx() }
                val screen = viewModel.screenSize
                val frameFit = min(
                    (canvasW - 2 * framePadding) / screen.width,
                    (canvasH - 2 * framePadding) / screen.height,
                ).coerceAtLeast(0.01f)
                val frameW = screen.width * frameFit
                val frameH = screen.height * frameFit
                val frameLeft = (canvasW - frameW) / 2f
                val frameTop = (canvasH - frameH) / 2f

                // Restore the effective crop (manual, else suggestion, else
                // auto-fit) once per wallpaper, after the canvas is measured —
                // matches what rotation and quick-apply would show.
                LaunchedEffect(entity?.id, canvasW, canvasH) {
                    val e = entity ?: return@LaunchedEffect
                    if (initializedForId == e.id || canvasW <= 0f) return@LaunchedEffect
                    val crop = e.effectiveCrop?.let { CropCalculator.ensureValid(it) }
                        ?: CropCalculator.autoFit(e.width, e.height, screen.width, screen.height)
                    val (z, ox, oy) = EditorMath.transformForCrop(
                        crop, e.width.toFloat(), e.height.toFloat(), frameW, frameH,
                    )
                    zoom = z
                    offsetX = ox
                    offsetY = oy
                    initializedForId = e.id
                }

                val image = bitmap
                if (entity == null || image == null) {
                    CircularProgressIndicator()
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(entity.id, frameW, frameH) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val minZoom = EditorMath.minZoom(imageW, imageH, frameW, frameH)
                                    zoom = (zoom * gestureZoom)
                                        .coerceIn(minZoom, EditorMath.MAX_ZOOM)
                                    val (cx, cy) = EditorMath.clampOffsets(
                                        imageW, imageH, frameW, frameH, zoom,
                                        offsetX + pan.x, offsetY + pan.y,
                                    )
                                    offsetX = cx
                                    offsetY = cy
                                }
                            },
                    ) {
                        val scale = EditorMath.coverScale(imageW, imageH, frameW, frameH) * zoom
                        val drawW = imageW * scale
                        val drawH = imageH * scale
                        val imgLeft = frameLeft + frameW / 2f + offsetX - drawW / 2f
                        val imgTop = frameTop + frameH / 2f + offsetY - drawH / 2f

                        drawImage(
                            image = image,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(image.width, image.height),
                            dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt()),
                            dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
                        )

                        // Dim everything outside the crop frame.
                        val scrim = Color.Black.copy(alpha = 0.65f)
                        drawRect(scrim, Offset(0f, 0f), Size(size.width, frameTop))
                        drawRect(scrim, Offset(0f, frameTop + frameH), Size(size.width, size.height - frameTop - frameH))
                        drawRect(scrim, Offset(0f, frameTop), Size(frameLeft, frameH))
                        drawRect(scrim, Offset(frameLeft + frameW, frameTop), Size(size.width - frameLeft - frameW, frameH))
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(frameLeft, frameTop),
                            size = Size(frameW, frameH),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }

                // Expose the measured frame geometry to the action buttons below.
                SideEffect { currentFrame = FrameGeometry(frameW, frameH) }
            }

            Text(
                "Pinch to zoom (out past the edge for black bars), drag to position. " +
                    "The frame is your screen (${viewModel.screenSize.width}×${viewModel.screenSize.height}).",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Repositions the live transform to show `crop` without saving it.
                fun jumpTo(crop: dev.dillieo.wallpaperbuddy.domain.NormalizedRect) {
                    val frame = currentFrame ?: return
                    val (z, ox, oy) = EditorMath.transformForCrop(
                        CropCalculator.ensureValid(crop), imageW, imageH, frame.width, frame.height,
                    )
                    zoom = z; offsetX = ox; offsetY = oy
                }

                OutlinedButton(
                    onClick = {
                        val e = entity ?: return@OutlinedButton
                        jumpTo(
                            CropCalculator.autoFit(
                                e.width, e.height,
                                viewModel.screenSize.width, viewModel.screenSize.height,
                            )
                        )
                        viewModel.clearCrop()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Auto-fit") }

                OutlinedButton(
                    onClick = {
                        val e = entity ?: return@OutlinedButton
                        // Preview the algorithm's suggestion specifically, even if
                        // a manual crop is saved. Falls back to auto-fit position
                        // when no suggestion has been computed yet.
                        jumpTo(
                            e.suggestedCrop ?: CropCalculator.autoFit(
                                e.width, e.height,
                                viewModel.screenSize.width, viewModel.screenSize.height,
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Suggest") }

                OutlinedButton(
                    onClick = { showPreview = true },
                    modifier = Modifier.weight(1f),
                ) { Text("Preview") }

                OutlinedButton(
                    onClick = {
                        val frame = currentFrame ?: return@OutlinedButton
                        if (entity != null) {
                            viewModel.saveCrop(
                                EditorMath.cropForTransform(
                                    imageW, imageH, frame.width, frame.height,
                                    zoom, offsetX, offsetY,
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Save") }

                Button(
                    onClick = { showApplyDialog = true },
                    modifier = Modifier.weight(1f),
                ) { Text("Apply…") }
            }
        }
    }

    if (showPreview && entity != null && bitmap != null) {
        currentFrame?.let { frame ->
            CropPreviewDialog(
                bitmap = bitmap!!,
                crop = EditorMath.cropForTransform(
                    imageW, imageH, frame.width, frame.height,
                    zoom, offsetX, offsetY,
                ),
                onDismiss = { showPreview = false },
            )
        }
    }

    if (showApplyDialog && entity != null) {
        ApplyTargetDialog(
            title = "Apply \"${entity.displayName}\"",
            onDismiss = { showApplyDialog = false },
            onTargetChosen = { target ->
                currentFrame?.let { frame ->
                    viewModel.apply(
                        EditorMath.cropForTransform(
                            imageW, imageH, frame.width, frame.height,
                            zoom, offsetX, offsetY,
                        ),
                        target,
                    )
                }
                showApplyDialog = false
            },
        )
    }
}

private data class FrameGeometry(val width: Float, val height: Float)

/**
 * Full-screen preview of exactly what the wallpaper will look like with the
 * current crop — the fastest way to sanity-check an off-center framing
 * without applying it. Tap anywhere to close.
 */
@Composable
private fun CropPreviewDialog(
    bitmap: androidx.compose.ui.graphics.ImageBitmap,
    crop: dev.dillieo.wallpaperbuddy.domain.NormalizedRect,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // The crop maps to the whole screen; place the full image
                // accordingly (parts beyond the crop clip, letterbox stays black).
                val dstLeft = (0f - crop.left) / crop.width * size.width
                val dstTop = (0f - crop.top) / crop.height * size.height
                val dstRight = (1f - crop.left) / crop.width * size.width
                val dstBottom = (1f - crop.top) / crop.height * size.height
                drawImage(
                    image = bitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(bitmap.width, bitmap.height),
                    dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                    dstSize = IntSize(
                        (dstRight - dstLeft).roundToInt().coerceAtLeast(1),
                        (dstBottom - dstTop).roundToInt().coerceAtLeast(1),
                    ),
                )
            }
            Text(
                "Preview — tap to close",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(24.dp),
            )
        }
    }
}
