package dev.shadow.sleeve

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.Result as ZxResult

/** Offline barcode rendering (ZXing core). */
object Barcode {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(16, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>) = size > 16
    }

    fun render(value: String, format: String, w: Int, h: Int): ImageBitmap? {
        val v = value.trim()
        if (v.isEmpty() || w <= 0 || h <= 0) return null
        val key = "$format|$w|$h|$v"
        cache[key]?.let { return it }
        val bmp = renderBitmap(v, format, w, h) ?: return null
        return bmp.asImageBitmap().also { cache[key] = it }
    }

    fun renderBitmap(value: String, format: String, w: Int, h: Int): Bitmap? {
        val v = value.trim()
        if (v.isEmpty() || w <= 0 || h <= 0) return null
        return runCatching {
            val f = BarcodeFormat.valueOf(format)
            val hints = mapOf(EncodeHintType.MARGIN to if (f == BarcodeFormat.QR_CODE) 1 else 10, EncodeHintType.CHARACTER_SET to "UTF-8")
            val m = MultiFormatWriter().encode(v, f, w, h, hints)
            val px = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) 0xFF000000.toInt() else -1 }
            Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    fun validate(value: String, format: String): String {
        val v = value.trim()
        if (v.isEmpty()) return ""
        return when {
            format == "EAN_13" && !v.matches(Regex("\\d{12,13}")) -> "EAN-13 needs 12 or 13 digits"
            format == "UPC_A" && !v.matches(Regex("\\d{11,12}")) -> "UPC-A needs 11 or 12 digits"
            format == "CODE_128" && v.length > 80 -> "Code 128 is limited to 80 characters"
            render(v, format, 200, 200) == null -> "This value can't be encoded in ${format.replace('_', ' ')}"
            else -> ""
        }
    }

    data class Scanned(val value: String, val format: String)

    private val hints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(
        BarcodeFormat.QR_CODE, BarcodeFormat.CODE_128, BarcodeFormat.EAN_13, BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93,
        BarcodeFormat.PDF_417, BarcodeFormat.AZTEC, BarcodeFormat.DATA_MATRIX, BarcodeFormat.ITF, BarcodeFormat.CODABAR,
    ))

    private fun newReader() = MultiFormatReader().apply { setHints(hints) }

    /** Decode a barcode/QR from a CameraX frame. Returns null when nothing is found. */
    fun decode(image: ImageProxy): Scanned? = runCatching {
        val plane = image.planes.firstOrNull() ?: return null
        val buf = plane.buffer.duplicate()
        val bytes = ByteArray(buf.remaining()).also { buf.get(it) }
        val rot = image.imageInfo.rotationDegrees
        val (w, h, data) = if (rot == 90 || rot == 270) rotateY(bytes, image.width, image.height, rot) else Triple(image.width, image.height, bytes)
        val source = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
        decodeSource(source)
    }.getOrNull()

    /** Decode from a gallery/bitmap image. Tries multiple passes for better detection. */
    fun decode(bitmap: Bitmap): Scanned? = runCatching {
        // Try original and downscaled variants.
        val variants = mutableListOf<Bitmap>()
        variants += bitmap
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim > 1600) {
            val scale = 1600f / maxDim.toFloat()
            variants += Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        } else if (maxDim < 800) {
            val scale = 1200f / maxDim.toFloat()
            variants += Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        }
        for (bmp in variants) {
            decodeBitmapPass(bmp)?.let { res ->
                variants.filter { it !== bitmap }.forEach { runCatching { it.recycle() } }
                return res
            }
            // Try rotated versions (common for phone photos)
            for (deg in listOf(90, 180, 270)) {
                val rotated = rotateBitmap(bmp, deg)
                val r = decodeBitmapPass(rotated)
                runCatching { rotated.recycle() }
                if (r != null) {
                    variants.filter { it !== bitmap }.forEach { runCatching { it.recycle() } }
                    return r
                }
            }
        }
        variants.filter { it !== bitmap }.forEach { runCatching { it.recycle() } }
        null
    }.getOrNull()

    private fun decodeBitmapPass(bitmap: Bitmap): Scanned? {
        val w = bitmap.width; val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        decodeSource(source)?.let { return it }
        // Try center crops (helps when QR is small in a large photo)
        val crops = listOf(0.75f, 0.5f)
        for (f in crops) {
            val cw = (w * f).toInt().coerceAtLeast(1)
            val ch = (h * f).toInt().coerceAtLeast(1)
            val left = ((w - cw) / 2).coerceAtLeast(0)
            val top = ((h - ch) / 2).coerceAtLeast(0)
            val cropPixels = IntArray(cw * ch)
            for (row in 0 until ch) {
                System.arraycopy(pixels, (top + row) * w + left, cropPixels, row * cw, cw)
            }
            val cropSource = RGBLuminanceSource(cw, ch, cropPixels)
            decodeSource(cropSource)?.let { return it }
        }
        return null
    }

    private fun decodeSource(source: com.google.zxing.LuminanceSource): Scanned? {
        val attempts = listOf(
            BinaryBitmap(HybridBinarizer(source)),
            BinaryBitmap(com.google.zxing.common.GlobalHistogramBinarizer(source)),
            BinaryBitmap(HybridBinarizer(source.invert())),
            BinaryBitmap(com.google.zxing.common.GlobalHistogramBinarizer(source.invert())),
        )
        for (bitmap in attempts) {
            val result: ZxResult = runCatching { newReader().decodeWithState(bitmap) }.getOrNull() ?: continue
            val fmt = result.barcodeFormat?.name ?: continue
            val text = result.text?.takeIf { it.isNotBlank() } ?: continue
            return Scanned(text, fmt)
        }
        return null
    }

    private fun rotateBitmap(src: Bitmap, degrees: Int): Bitmap {
        val m = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun rotateY(data: ByteArray, width: Int, height: Int, rotation: Int): Triple<Int, Int, ByteArray> {
        val out = ByteArray(data.size)
        var i = 0
        if (rotation == 90) {
            for (x in 0 until width) for (y in height - 1 downTo 0) out[i++] = data[y * width + x]
            return Triple(height, width, out)
        }
        // 270
        for (x in width - 1 downTo 0) for (y in 0 until height) out[i++] = data[y * width + x]
        return Triple(height, width, out)
    }
}
