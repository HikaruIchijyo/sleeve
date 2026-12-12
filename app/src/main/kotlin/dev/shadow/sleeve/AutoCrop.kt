package dev.shadow.sleeve

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Best-effort document/card crop: trims low-contrast borders. No ML deps. */
fun autoCropBitmap(src: Bitmap, maxDim: Int = 1600): Bitmap {
    val scaled = scaleForCrop(src, maxDim)
    val rect = suggestCropRect(scaled) ?: return scaled
    val out = Bitmap.createBitmap(scaled, rect.left, rect.top, rect.width(), rect.height())
    if (out !== scaled && scaled !== src) scaled.recycle()
    return out
}

/** Suggest a crop rect in bitmap coordinates, or null when no confident crop. */
fun suggestCropRect(src: Bitmap, maxDim: Int = 1600): Rect? {
    val bmp = scaleForCrop(src, maxDim)
    val w = bmp.width; val h = bmp.height
    if (w < 40 || h < 40) return null
    val pixels = IntArray(w * h)
    bmp.getPixels(pixels, 0, w, 0, 0, w, h)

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
    val thresh = 24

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

    val minRow = max(2, w / 90)
    val minCol = max(2, h / 90)
    fun firstPass(counts: IntArray, min: Int): Pair<Int, Int> {
        var a = 0; while (a < counts.size && counts[a] < min) a++
        var b = counts.lastIndex; while (b > a && counts[b] < min) b--
        return a to b
    }
    var (top, bottom) = firstPass(rowCount, minRow)
    var (left, right) = firstPass(colCount, minCol)

    // Add a small margin.
    val marginX = ((right - left) * 0.025f).toInt().coerceAtLeast(6)
    val marginY = ((bottom - top) * 0.025f).toInt().coerceAtLeast(6)
    left = (left - marginX).coerceAtLeast(0)
    top = (top - marginY).coerceAtLeast(0)
    right = (right + marginX).coerceAtMost(w - 1)
    bottom = (bottom + marginY).coerceAtMost(h - 1)

    val cw = (right - left + 1).coerceAtLeast(1)
    val ch = (bottom - top + 1).coerceAtLeast(1)
    val areaRatio = (cw * ch).toFloat() / (w * h).toFloat()
    if (areaRatio < 0.12f || areaRatio > 0.985f) return null

    // Map back if we scaled a different bitmap instance.
    if (bmp === src) return Rect(left, top, right + 1, bottom + 1)
    val sx = src.width.toFloat() / bmp.width.toFloat()
    val sy = src.height.toFloat() / bmp.height.toFloat()
    val mapped = Rect(
        (left * sx).toInt().coerceIn(0, src.width - 2),
        (top * sy).toInt().coerceIn(0, src.height - 2),
        ((right + 1) * sx).toInt().coerceIn(1, src.width),
        ((bottom + 1) * sy).toInt().coerceIn(1, src.height)
    )
    if (mapped.width() < 20 || mapped.height() < 20) return null
    return mapped
}

private fun scaleForCrop(src: Bitmap, maxDim: Int): Bitmap {
    val m = max(src.width, src.height)
    if (m <= maxDim) return src
    val s = maxDim.toFloat() / m.toFloat()
    return Bitmap.createScaledBitmap(src, (src.width * s).toInt().coerceAtLeast(1), (src.height * s).toInt().coerceAtLeast(1), true)
}
