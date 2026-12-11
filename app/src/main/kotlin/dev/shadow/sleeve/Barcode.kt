package dev.shadow.sleeve

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter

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
        return runCatching {
            val f = BarcodeFormat.valueOf(format)
            val hints = mapOf(EncodeHintType.MARGIN to if (f == BarcodeFormat.QR_CODE) 1 else 10, EncodeHintType.CHARACTER_SET to "UTF-8")
            val m = MultiFormatWriter().encode(v, f, w, h, hints)
            val px = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) 0xFF000000.toInt() else -1 }
            Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888).asImageBitmap().also { cache[key] = it }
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
}
