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

    /** Decode from a gallery/bitmap image. */
    fun decode(bitmap: Bitmap): Scanned? = runCatching {
        val w = bitmap.width; val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        decodeSource(source)
    }.getOrNull()

    private fun decodeSource(source: com.google.zxing.LuminanceSource): Scanned? {
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        val reader = newReader()
        val result: ZxResult = runCatching { reader.decodeWithState(bitmap) }.getOrElse {
            // try inverted for white-on-dark codes
            runCatching { newReader().decodeWithState(BinaryBitmap(HybridBinarizer(source.invert()))) }.getOrNull()
        } ?: return null
        val fmt = result.barcodeFormat?.name ?: return null
        val text = result.text?.takeIf { it.isNotBlank() } ?: return null
        return Scanned(text, fmt)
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
