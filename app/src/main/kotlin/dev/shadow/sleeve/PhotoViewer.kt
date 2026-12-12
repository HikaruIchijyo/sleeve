package dev.shadow.sleeve

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var edit by remember { mutableStateOf(false) }
    var rot by remember { mutableIntStateOf(0) }
    val src = remember(file.path, file.lastModified()) { BitmapFactory.decodeFile(file.path) }
    val rotated = remember(src, rot) {
        if (src == null || rot % 360 == 0) src
        else {
            val m = android.graphics.Matrix().apply { postRotate(rot.toFloat()) }
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        }
    }
    val img = remember(rotated) { rotated?.asImageBitmap() }
    val changed = edit || rot % 360 != 0

    BackHandler { onClose() }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onSizeChanged { boxSize = it }
            .pointerInput(edit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (edit || scale > 1f) {
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offsetX += pan.x
                        offsetY += pan.y
                        if (scale <= 1f) { offsetX = 0f; offsetY = 0f }
                    }
                }
            }
    ) {
        if (img != null) {
            Image(
                img, "Photo",
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale; scaleY = scale
                    translationX = offsetX; translationY = offsetY
                },
                contentScale = ContentScale.Fit
            )
        } else {
            Text("Couldn't load image", color = Color.White, modifier = Modifier.align(Alignment.Center))
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp).align(Alignment.TopCenter), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("‹", "Close", tint = Color.White, onClick = onClose)
            Text(if (edit) "Adjust photo" else "Photo", color = Color.White, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            if (canEdit && onSave != null && rotated != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundBtn("↻", "Rotate", tint = Color.White) { rot = (rot + 90) % 360; scale = 1f; offsetX = 0f; offsetY = 0f }
                    if (changed) {
                        Pill("Save") {
                            val out = if (edit || scale > 1f || offsetX != 0f || offsetY != 0f) cropVisible(rotated, boxSize, scale, offsetX, offsetY) ?: rotated else rotated
                            onSave(out)
                            edit = false
                        }
                    } else {
                        Pill("Adjust", false) { edit = true; scale = 1f; offsetX = 0f; offsetY = 0f }
                    }
                }
            } else {
                Spacer(Modifier.size(46.dp))
            }
        }

        if (edit) {
            Text("Pinch to zoom, drag to position. Tap ↻ to rotate. Save when ready.", color = Color(0xCCFFFFFF), style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp))
        } else if (canEdit && onSave != null && rotated != null) {
            Text("Use ↻ to rotate or Adjust to crop.", color = Color(0x99FFFFFF), style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp))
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
