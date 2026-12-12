package dev.shadow.sleeve

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PhotoViewer(
    file: File,
    canEdit: Boolean = false,
    onClose: () -> Unit,
    onSave: ((Bitmap) -> Unit)? = null,
    onDetectCode: ((Bitmap) -> Unit)? = null,
) {
    val src = remember(file.path, file.lastModified()) { BitmapFactory.decodeFile(file.path) }
    if (src == null) {
        Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            RoundBtn("‹", "Close", tint = Color.White, onClick = onClose)
            Text("Couldn't load image", color = Color.White)
        }
        return
    }
    CropEditor(
        source = src,
        title = "Photo",
        confirmLabel = "Save",
        startInEdit = false,
        showAdjust = canEdit && onSave != null,
        onClose = onClose,
        onConfirm = { bmp -> if (onSave != null) onSave(bmp) else onClose() },
        onDetectCode = onDetectCode,
    )
}

private enum class DragMode { NONE, MOVE, TL, TR, BL, BR, L, T, R, B, IMAGE }

@Composable
fun CropEditor(
    source: Bitmap,
    title: String = "Crop photo",
    confirmLabel: String = "Save",
    startInEdit: Boolean = true,
    showAdjust: Boolean = true,
    onClose: () -> Unit,
    onConfirm: (Bitmap) -> Unit,
    onDetectCode: ((Bitmap) -> Unit)? = null,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var edit by remember { mutableStateOf(startInEdit) }
    var rot by remember { mutableIntStateOf(0) }
    val rotated = remember(source, rot) {
        if (rot % 360 == 0) source
        else {
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
        }
    }
    val img = remember(rotated) { rotated.asImageBitmap() }
    var cropRect by remember { mutableStateOf<RectF?>(null) }
    var activeDrag by remember { mutableStateOf(DragMode.NONE) }

    LaunchedEffect(boxSize, edit, rot) {
        if (edit && boxSize.width > 0 && boxSize.height > 0 && cropRect == null) ensureCropRect()
    }

    fun imageBounds(): RectF {
        val bw = rotated.width.toFloat(); val bh = rotated.height.toFloat()
        val vw = boxSize.width.toFloat().coerceAtLeast(1f); val vh = boxSize.height.toFloat().coerceAtLeast(1f)
        val fit = min(vw / bw, vh / bh)
        val dw = bw * fit * scale
        val dh = bh * fit * scale
        val cx = vw / 2f + offsetX
        val cy = vh / 2f + offsetY
        return RectF(cx - dw / 2f, cy - dh / 2f, cx + dw / 2f, cy + dh / 2f)
    }

    fun defaultCropRect(): RectF {
        val b = imageBounds()
        val insetX = b.width() * 0.06f
        val insetY = b.height() * 0.06f
        return RectF(b.left + insetX, b.top + insetY, b.right - insetX, b.bottom - insetY)
    }

    fun ensureCropRect(): RectF {
        val c = cropRect
        if (c != null && c.width() > 80f && c.height() > 80f) return c
        val b = imageBounds()
        val suggested = suggestCropRect(rotated)
        val d = if (suggested != null) {
            val bw = rotated.width.toFloat(); val bh = rotated.height.toFloat()
            RectF(b.left + suggested.left / bw * b.width(), b.top + suggested.top / bh * b.height(), b.left + suggested.right / bw * b.width(), b.top + suggested.bottom / bh * b.height())
        } else defaultCropRect()
        cropRect = d
        return d
    }

    fun resetView() {
        scale = 1f; offsetX = 0f; offsetY = 0f
        cropRect = null
    }

    fun autoCropRect() {
        val b = imageBounds()
        val suggested = suggestCropRect(rotated) ?: run { cropRect = defaultCropRect(); return }
        // map bitmap rect to view rect
        val bw = rotated.width.toFloat(); val bh = rotated.height.toFloat()
        val left = b.left + suggested.left / bw * b.width()
        val top = b.top + suggested.top / bh * b.height()
        val right = b.left + suggested.right / bw * b.width()
        val bottom = b.top + suggested.bottom / bh * b.height()
        cropRect = RectF(left, top, right, bottom)
    }

    fun hitTest(pos: Offset, r: RectF): DragMode {
        val radius = 44f
        fun near(x: Float, y: Float) = abs(pos.x - x) <= radius && abs(pos.y - y) <= radius
        val nearLeft = abs(pos.x - r.left) <= radius
        val nearRight = abs(pos.x - r.right) <= radius
        val nearTop = abs(pos.y - r.top) <= radius
        val nearBottom = abs(pos.y - r.bottom) <= radius
        val inX = pos.x in (r.left - radius)..(r.right + radius)
        val inY = pos.y in (r.top - radius)..(r.bottom + radius)
        return when {
            near(r.left, r.top) -> DragMode.TL
            near(r.right, r.top) -> DragMode.TR
            near(r.left, r.bottom) -> DragMode.BL
            near(r.right, r.bottom) -> DragMode.BR
            nearLeft && inY -> DragMode.L
            nearRight && inY -> DragMode.R
            nearTop && inX -> DragMode.T
            nearBottom && inX -> DragMode.B
            r.contains(pos.x, pos.y) -> DragMode.MOVE
            else -> DragMode.IMAGE
        }
    }

    fun moveCrop(mode: DragMode, dx: Float, dy: Float) {
        val r = RectF(ensureCropRect())
        val b = imageBounds()
        val minSize = 120f
        when (mode) {
            DragMode.MOVE -> { r.offset(dx, dy) }
            DragMode.TL -> { r.left += dx; r.top += dy }
            DragMode.TR -> { r.right += dx; r.top += dy }
            DragMode.BL -> { r.left += dx; r.bottom += dy }
            DragMode.BR -> { r.right += dx; r.bottom += dy }
            DragMode.L -> { r.left += dx }
            DragMode.R -> { r.right += dx }
            DragMode.T -> { r.top += dy }
            DragMode.B -> { r.bottom += dy }
            else -> {}
        }
        // normalize min size
        if (r.width() < minSize) {
            if (mode == DragMode.TL || mode == DragMode.BL || mode == DragMode.L) r.left = r.right - minSize else r.right = r.left + minSize
        }
        if (r.height() < minSize) {
            if (mode == DragMode.TL || mode == DragMode.TR || mode == DragMode.T) r.top = r.bottom - minSize else r.bottom = r.top + minSize
        }
        // clamp inside image bounds
        if (mode == DragMode.MOVE) {
            if (r.left < b.left) r.offset(b.left - r.left, 0f)
            if (r.top < b.top) r.offset(0f, b.top - r.top)
            if (r.right > b.right) r.offset(b.right - r.right, 0f)
            if (r.bottom > b.bottom) r.offset(0f, b.bottom - r.bottom)
        } else {
            r.left = r.left.coerceIn(b.left, b.right - minSize)
            r.top = r.top.coerceIn(b.top, b.bottom - minSize)
            r.right = r.right.coerceIn(r.left + minSize, b.right)
            r.bottom = r.bottom.coerceIn(r.top + minSize, b.bottom)
        }
        cropRect = r
    }

    fun croppedBitmap(): Bitmap {
        val b = imageBounds()
        val r = cropRect ?: b
        // intersect crop with image bounds
        val leftV = max(r.left, b.left)
        val topV = max(r.top, b.top)
        val rightV = min(r.right, b.right)
        val bottomV = min(r.bottom, b.bottom)
        val bw = rotated.width.toFloat(); val bh = rotated.height.toFloat()
        val x1 = ((leftV - b.left) / b.width() * bw).roundToInt().coerceIn(0, rotated.width - 1)
        val y1 = ((topV - b.top) / b.height() * bh).roundToInt().coerceIn(0, rotated.height - 1)
        val x2 = ((rightV - b.left) / b.width() * bw).roundToInt().coerceIn(x1 + 1, rotated.width)
        val y2 = ((bottomV - b.top) / b.height() * bh).roundToInt().coerceIn(y1 + 1, rotated.height)
        return runCatching { Bitmap.createBitmap(rotated, x1, y1, (x2 - x1).coerceAtLeast(1), (y2 - y1).coerceAtLeast(1)) }.getOrElse { rotated }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onSizeChanged { boxSize = it }
            .pointerInput(edit, rotated, boxSize) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startCrop = if (edit) ensureCropRect() else RectF()
                    val mode = if (edit) hitTest(down.position, startCrop) else DragMode.IMAGE
                    activeDrag = mode
                    var last = down.position
                    var lastCentroid = down.position
                    var lastZoom = 1f
                    // consume
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        val centroid = event.calculateCentroid(useCurrent = true)
                        val pan = event.calculatePan(useCurrent = true)
                        val zoom = event.calculateZoom(useCurrent = true)
                        val moved = change.positionChanged()
                        if (moved || zoom != 1f) {
                            if (event.changes.size > 1) {
                                // pinch zoom image
                                scale = (scale * zoom).coerceIn(1f, 8f)
                                offsetX += centroid.x - lastCentroid.x
                                offsetY += centroid.y - lastCentroid.y
                            } else if (edit && mode != DragMode.IMAGE && mode != DragMode.NONE) {
                                moveCrop(mode, change.position.x - last.x, change.position.y - last.y)
                            } else {
                                // pan image
                                offsetX += pan.x
                                offsetY += pan.y
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        last = change.position
                        lastCentroid = centroid
                        lastZoom = zoom
                    }
                    activeDrag = DragMode.NONE
                }
            }
    ) {
        Image(
            img, "Photo",
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offsetX; translationY = offsetY
            },
            contentScale = ContentScale.Fit
        )

        if (edit && boxSize.width > 0 && boxSize.height > 0) {
            val r = ensureCropRect()
            Canvas(Modifier.fillMaxSize()) {
                val dim = Color(0xAA000000)
                // dim outside crop
                drawRect(dim, size = Size(size.width, r.top.coerceAtLeast(0f)))
                drawRect(dim, topLeft = Offset(0f, r.top), size = Size(r.left.coerceAtLeast(0f), r.height()))
                drawRect(dim, topLeft = Offset(r.right, r.top), size = Size((size.width - r.right).coerceAtLeast(0f), r.height()))
                drawRect(dim, topLeft = Offset(0f, r.bottom), size = Size(size.width, (size.height - r.bottom).coerceAtLeast(0f)))
                // border
                drawRect(Color(0xFFF2F2F2), topLeft = Offset(r.left, r.top), size = Size(r.width(), r.height()), style = Stroke(2.dp.toPx()))
                // grid
                val thirdW = r.width() / 3f
                val thirdH = r.height() / 3f
                val grid = Color(0x66FFFFFF)
                drawLine(grid, Offset(r.left + thirdW, r.top), Offset(r.left + thirdW, r.bottom), 1.dp.toPx())
                drawLine(grid, Offset(r.left + thirdW * 2, r.top), Offset(r.left + thirdW * 2, r.bottom), 1.dp.toPx())
                drawLine(grid, Offset(r.left, r.top + thirdH), Offset(r.right, r.top + thirdH), 1.dp.toPx())
                drawLine(grid, Offset(r.left, r.top + thirdH * 2), Offset(r.right, r.top + thirdH * 2), 1.dp.toPx())
                // corner handles
                val handle = 18.dp.toPx()
                val stroke = 4.dp.toPx()
                val c = Stream.Lime
                fun corner(x: Float, y: Float, sx: Float, sy: Float) {
                    drawLine(c, Offset(x, y), Offset(x + sx * handle, y), stroke)
                    drawLine(c, Offset(x, y), Offset(x, y + sy * handle), stroke)
                }
                corner(r.left, r.top, 1f, 1f)
                corner(r.right, r.top, -1f, 1f)
                corner(r.left, r.bottom, 1f, -1f)
                corner(r.right, r.bottom, -1f, -1f)
            }
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp).align(Alignment.TopCenter), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("‹", "Close", tint = Color.White, onClick = onClose)
            Text(if (edit) "Adjust crop" else title, color = Color.White, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            if (showAdjust) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundBtn("↻", "Rotate", tint = Color.White) { rot = (rot + 90) % 360; scale = 1f; offsetX = 0f; offsetY = 0f; cropRect = null }
                    Pill(confirmLabel) { onConfirm(croppedBitmap()) }
                }
            } else {
                Spacer(Modifier.size(46.dp))
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (edit) "Drag corners/edges to crop. Drag inside to move crop. Pinch to zoom photo."
                else "Tap Adjust to crop, rotate, or detect a code.",
                color = Color(0xDDFFFFFF), style = androidx.compose.material3.MaterialTheme.typography.bodySmall
            )
            if (showAdjust) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(if (edit) "Reset" else "Adjust", false) {
                        if (edit) { resetView() } else { edit = true; ensureCropRect() }
                    }
                    if (edit) Pill("Auto", false) { autoCropRect() }
                    if (edit && onDetectCode != null) Pill("Detect code", false) { onDetectCode(croppedBitmap()) }
                    if (!edit && onDetectCode != null) Pill("Detect code", false) { edit = true; ensureCropRect() }
                    if (!edit) Pill("Done", false) { onClose() }
                }
            }
        }
    }
}
