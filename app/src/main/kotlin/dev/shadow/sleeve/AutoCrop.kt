package dev.shadow.sleeve

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Best-effort document/card crop: trims low-contrast borders. No ML deps. */
fun autoCropBitmap(src: Bitmap, maxDim: Int = 1600): Bitmap {
    val scaled = scaleForCrop(src, maxDim)
    val w = scaled.width; val h = scaled.height
    if (w < 40 || h < 40) return scaled
    val pixels = IntArray(w * h)
    scaled.getPixels(pixels, 0, w, 0, 0, w, h)

    fun lum(i: Int): Int {
        val c = pixels[i]
        return (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100
    }

    // Sample border luminance as "background".
    val samples = ArrayList<Int>(w * 4 + h * 4)
    for (x in 0 until w) { samples.add(lum(x)); samples.add(lum((h - 1) * w + x)) }
    for (y in 0 until h) { samples.add(lum(y * w)); samples.add(lum(y * w + (w - 1))) }
    samples.sort()
    val bg = samples[samples.size / 2]
    val thresh = 28

    // Row/column energy: count pixels different from background.
    val rowCount = IntArray(h)
    val colCount = IntArray(w)
    for (y in 0 until h) {
        var rc = 0
        val off = y * w
        for (x in 0 until w) {
            if (abs(lum(off + x) - bg) > thresh) { rc++; colCount[x]++ }
        }
        rowCount[y] = rc
    }

    val minRow = max(2, w / 80)
    val minCol = max(2, h / 80)
    var top = 0; while (top < h && rowCount[top] < minRow) top++
    var bottom = h - 1; while (bottom > top && rowCount[bottom] < minRow) bottom--
    var left = 0; while (left < w && colCount[left] < minCol) left++
    var right = w - 1; while (right > left && colCount[right] < minCol) right--

    // Add a small margin.
    val marginX = ((right - left) * 0.03f).toInt().coerceAtLeast(4)
    val marginY = ((bottom - top) * 0.03f).toInt().coerceAtLeast(4)
    left = (left - marginX).coerceAtLeast(0)
    top = (top - marginY).coerceAtLeast(0)
    right = (right + marginX).coerceAtMost(w - 1)
    bottom = (bottom + marginY).coerceAtMost(h - 1)

    val cw = (right - left + 1).coerceAtLeast(1)
    val ch = (bottom - top + 1).coerceAtLeast(1)
    // If crop is too small or almost whole image, return scaled original.
    val areaRatio = (cw * ch).toFloat() / (w * h).toFloat()
    if (areaRatio < 0.15f || areaRatio > 0.98f) return scaled
    val out = Bitmap.createBitmap(scaled, left, top, cw, ch)
    if (out !== scaled && scaled !== src) scaled.recycle()
    return out
}

private fun scaleForCrop(src: Bitmap, maxDim: Int): Bitmap {
    val m = max(src.width, src.height)
    if (m <= maxDim) return src
    val s = maxDim.toFloat() / m.toFloat()
    return Bitmap.createScaledBitmap(src, (src.width * s).toInt().coerceAtLeast(1), (src.height * s).toInt().coerceAtLeast(1), true)
}
