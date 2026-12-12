package dev.shadow.sleeve

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun PhotoViewer(
    file: File,
    canEdit: Boolean = false,
    onClose: () -> Unit,
    onSave: ((Bitmap) -> Unit)? = null,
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
        onConfirm = { bmp -> if (onSave != null) onSave(bmp) else onClose() }
    )
}

/** Crop/rotate editor used for captured photos and existing images. */
@Composable
fun CropEditor(
    source: Bitmap,
    title: String = "Crop photo",
    confirmLabel: String = "Save",
    startInEdit: Boolean = true,
    showAdjust: Boolean = true,
    onClose: () -> Unit,
    onConfirm: (Bitmap) -> Unit,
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
            val m = android.graphics.Matrix().apply { postRotate(rot.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
        }
    }
    val img = remember(rotated) { rotated.asImageBitmap() }
    val changed = edit || rot % 360 != 0

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onSizeChanged { boxSize = it }
            .pointerInput(edit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (edit) {
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offsetX += pan.x
                        offsetY += pan.y
                    }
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

        if (edit) {
            Box(Modifier.fillMaxSize().padding(24.dp).padding(top = 90.dp, bottom = 120.dp)) {
                Box(Modifier.fillMaxSize().border(1.dp, Color(0x88FFFFFF), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)))
            }
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp).align(Alignment.TopCenter), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("‹", "Close", tint = Color.White, onClick = onClose)
            Text(if (edit) "Adjust / crop" else title, color = Color.White, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            if (showAdjust) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundBtn("↻", "Rotate", tint = Color.White) { rot = (rot + 90) % 360; scale = 1f; offsetX = 0f; offsetY = 0f }
                    Pill(confirmLabel) {
                        val out = if (changed) (cropVisible(rotated, boxSize, scale, offsetX, offsetY) ?: rotated) else rotated
                        onConfirm(out)
                    }
                }
            } else {
                Spacer(Modifier.size(46.dp))
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (edit) "Pinch to zoom, drag to position, rotate, then save." else "Tap Crop to adjust.", color = Color(0xDDFFFFFF), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            if (showAdjust) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(if (edit) "Reset" else "Crop", false) {
                        if (edit) { scale = 1f; offsetX = 0f; offsetY = 0f; rot = 0 } else { edit = true }
                    }
                    if (!edit) Pill("Done", false) { onClose() }
                }
            }
        }
    }
}

private fun cropVisible(src: Bitmap, box: IntSize, scale: Float, offsetX: Float, offsetY: Float): Bitmap? {
    if (box.width <= 0 || box.height <= 0) return src
    val bw = src.width.toFloat(); val bh = src.height.toFloat()
    val vw = box.width.toFloat(); val vh = box.height.toFloat()
    // ContentScale.Fit base scale
    val fit = minOf(vw / bw, vh / bh)
    val dispW = bw * fit * scale
    val dispH = bh * fit * scale
    // image center in view coords
    val cx = vw / 2f + offsetX
    val cy = vh / 2f + offsetY
    val left = cx - dispW / 2f
    val top = cy - dispH / 2f
    // map view rect (0,0,vw,vh) to bitmap coords
    val x1 = ((0f - left) / dispW * bw).roundToInt().coerceIn(0, src.width - 1)
    val y1 = ((0f - top) / dispH * bh).roundToInt().coerceIn(0, src.height - 1)
    val x2 = ((vw - left) / dispW * bw).roundToInt().coerceIn(x1 + 1, src.width)
    val y2 = ((vh - top) / dispH * bh).roundToInt().coerceIn(y1 + 1, src.height)
    val w = (x2 - x1).coerceAtLeast(1)
    val h = (y2 - y1).coerceAtLeast(1)
    return runCatching { Bitmap.createBitmap(src, x1, y1, w, h) }.getOrNull()
}
