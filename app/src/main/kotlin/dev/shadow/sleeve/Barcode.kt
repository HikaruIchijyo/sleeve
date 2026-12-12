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
import com.google.zxing.Result as ZxResult
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer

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

    private val FORMATS_2D = listOf(BarcodeFormat.QR_CODE, BarcodeFormat.AZTEC, BarcodeFormat.DATA_MATRIX, BarcodeFormat.PDF_417)
    private val FORMATS_1D = listOf(
        BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93,
        BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
        BarcodeFormat.ITF, BarcodeFormat.CODABAR,
    )

    private fun hintsFor(formats: List<BarcodeFormat>) = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to formats,
        DecodeHintType.CHARACTER_SET to "UTF-8",
        DecodeHintType.ALSO_INVERTED to true,
    )

    private fun reader(formats: List<BarcodeFormat>) = MultiFormatReader().apply { setHints(hintsFor(formats)) }

    fun plausible(scan: Scanned): Boolean {
        val v = scan.value.trim()
        if (v.isEmpty()) return false
        return when (scan.format) {
            "EAN_13" -> v.matches(Regex("\\d{12,13}"))
            "EAN_8" -> v.matches(Regex("\\d{7,8}"))
            "UPC_A" -> v.matches(Regex("\\d{11,12}"))
            "UPC_E" -> v.matches(Regex("\\d{6,8}"))
            "ITF" -> v.matches(Regex("\\d{6,}"))
            "CODE_39" -> v.length in 2..80 && v.matches(Regex("[0-9A-Z\\-\\. \\$/+%]+"))
            "CODABAR" -> v.length in 2..80 && v.matches(Regex("[0-9A-Da-d\\-\\$:/\\.\\+]+"))
            "CODE_93" -> v.length in 1..80
            "CODE_128" -> v.length in 1..120
            "QR_CODE", "AZTEC", "DATA_MATRIX", "PDF_417" -> v.isNotBlank()
            else -> v.isNotBlank()
        }
    }

    /** Decode a barcode/QR from a CameraX frame. Returns null when nothing is found. */
    fun decode(image: ImageProxy): Scanned? = runCatching {
        val plane = image.planes.firstOrNull() ?: return null
        val buf = plane.buffer.duplicate()
        val bytes = ByteArray(buf.remaining()).also { buf.get(it) }
        val rot = image.imageInfo.rotationDegrees
        val (w, h, data) = if (rot == 90 || rot == 270) rotateY(bytes, image.width, image.height, rot) else Triple(image.width, image.height, bytes)
        val source = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
        decodeSourceBest(source)
    }.getOrNull()

    /** Decode from a gallery/bitmap image. Returns best/first plausible result. */
    fun decode(bitmap: Bitmap): Scanned? = decodeAll(bitmap).firstOrNull()

    /** Decode all plausible unique codes from an image (2D first, then 1D). */
    fun decodeAll(bitmap: Bitmap): List<Scanned> = runCatching {
        val found = linkedMapOf<String, Scanned>()
        fun addAll(items: List<Scanned>) { items.filter { plausible(it) }.forEach { found.putIfAbsent(it.format + "|" + it.value, it) } }

        val variants = buildVariants(bitmap)
        try {
            // Pass 1: 2D formats first (prevents false 1D hits on textured cards/photos).
            for (bmp in variants) {
                addAll(decodeBitmapPassAll(bmp, FORMATS_2D))
                if (found.isNotEmpty()) continue
                for (deg in listOf(90, 180, 270)) {
                    val rotated = rotateBitmap(bmp, deg)
                    addAll(decodeBitmapPassAll(rotated, FORMATS_2D))
                    runCatching { rotated.recycle() }
                }
            }
            // Pass 2: 1D only when no 2D found.
            if (found.isEmpty()) {
                for (bmp in variants) {
                    addAll(decodeBitmapPassAll(bmp, FORMATS_1D))
                    for (deg in listOf(90, 180, 270)) {
                        val rotated = rotateBitmap(bmp, deg)
                        addAll(decodeBitmapPassAll(rotated, FORMATS_1D))
                        runCatching { rotated.recycle() }
                    }
                }
            }
        } finally {
            variants.filter { it !== bitmap }.forEach { runCatching { it.recycle() } }
        }
        found.values.toList()
    }.getOrDefault(emptyList())

    private fun buildVariants(bitmap: Bitmap): List<Bitmap> {
        val variants = mutableListOf(bitmap)
        val maxDim = maxOf(bitmap.width, bitmap.height)
        when {
            maxDim > 1800 -> {
                val scale = 1600f / maxDim.toFloat()
                variants += Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
            }
            maxDim < 900 -> {
                val scale = 1400f / maxDim.toFloat()
                variants += Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
            }
        }
        return variants
    }

    private fun decodeBitmapPassAll(bitmap: Bitmap, formats: List<BarcodeFormat>): List<Scanned> {
        val w = bitmap.width; val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = linkedMapOf<String, Scanned>()
        fun add(s: Scanned?) { if (s != null && plausible(s)) out.putIfAbsent(s.format + "|" + s.value, s) }

        add(decodeSource(RGBLuminanceSource(w, h, pixels), formats))
        // center crops help when QR is small in a large photo/document
        for (f in listOf(0.75f, 0.55f, 0.35f)) {
            val cw = (w * f).toInt().coerceAtLeast(1)
            val ch = (h * f).toInt().coerceAtLeast(1)
            val left = ((w - cw) / 2).coerceAtLeast(0)
            val top = ((h - ch) / 2).coerceAtLeast(0)
            val cropPixels = IntArray(cw * ch)
            for (row in 0 until ch) {
                System.arraycopy(pixels, (top + row) * w + left, cropPixels, row * cw, cw)
            }
            add(decodeSource(RGBLuminanceSource(cw, ch, cropPixels), formats))
        }
        return out.values.toList()
    }

    private fun decodeSourceBest(source: com.google.zxing.LuminanceSource): Scanned? {
        decodeSource(source, FORMATS_2D)?.let { return it }
        return decodeSource(source, FORMATS_1D)
    }

    private fun decodeSource(source: com.google.zxing.LuminanceSource, formats: List<BarcodeFormat>): Scanned? {
        val attempts = listOf(
            BinaryBitmap(HybridBinarizer(source)),
            BinaryBitmap(GlobalHistogramBinarizer(source)),
            BinaryBitmap(HybridBinarizer(source.invert())),
            BinaryBitmap(GlobalHistogramBinarizer(source.invert())),
        )
        val r = reader(formats)
        for (bitmap in attempts) {
            val result: ZxResult = runCatching { r.decodeWithState(bitmap) }.getOrNull() ?: continue
            val fmt = result.barcodeFormat?.name ?: continue
            val text = result.text?.takeIf { it.isNotBlank() } ?: continue
            val scanned = Scanned(text, fmt)
            if (plausible(scanned)) return scanned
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
