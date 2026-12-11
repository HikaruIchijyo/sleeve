package dev.shadow.sleeve

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

/** Local JSON store. No network, no accounts. Same document shape as the Java build. */
class Store(private val ctx: Context) {
    private val file = File(ctx.filesDir, "sleeve.json")
    private val prefs = ctx.getSharedPreferences("sleeve", Context.MODE_PRIVATE)
    var cards by mutableStateOf(listOf<Card>()); private set
    var folders by mutableStateOf(listOf<Folder>()); private set
    var hidePreviews by mutableStateOf(prefs.getBoolean("hide", false)); private set
    var trueBlack by mutableStateOf(prefs.getBoolean("trueBlack", false)); private set
    var autoBackup by mutableStateOf(prefs.getBoolean("autoBackup", false)); private set
    var backupUri by mutableStateOf(prefs.getString("backupUri", "") ?: ""); private set
    var lastBackup by mutableStateOf(prefs.getLong("lastBackup", 0L)); private set
    var sortBy by mutableStateOf(prefs.getString("sortBy", "manual") ?: "manual"); private set
    var viewStyle by mutableStateOf(prefs.getString("viewStyle", "stack") ?: "stack"); private set

    init { runCatching { if (file.exists()) load(JSONObject(file.readText())) } }

    private fun load(r: JSONObject, merge: Boolean = false) {
        val cs = r.optJSONArray("cards") ?: JSONArray()
        val fs = r.optJSONArray("folders") ?: JSONArray()
        val newCards = (0 until cs.length()).map { Card.fromJson(cs.getJSONObject(it)) }
        val newFolders = (0 until fs.length()).map { fs.getJSONObject(it).let { f -> Folder(f.optString("id"), f.optString("name")) } }
        cards = if (merge) cards + newCards.filter { n -> cards.none { it.id == n.id } } else newCards
        folders = if (merge) folders + newFolders.filter { n -> folders.none { it.id == n.id } } else newFolders
    }

    fun toJson() = JSONObject().apply {
        put("app", "Sleeve")
        put("cards", JSONArray().also { a -> cards.forEach { a.put(it.toJson()) } })
        put("folders", JSONArray().also { a -> folders.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name)) } })
    }

    private fun save() {
        runCatching { file.writeText(toJson().toString()) }
        if (autoBackup && backupUri.isNotBlank()) backupToUri(Uri.parse(backupUri), silent = true)
    }
    private fun commit(c: List<Card>) { cards = c; save() }

    fun upsert(c: Card) = commit(if (cards.any { it.id == c.id }) cards.map { if (it.id == c.id) c else it } else listOf(c) + cards)
    fun delete(id: String) {
        runCatching { File(ctx.filesDir, "cards/$id").deleteRecursively() }
        commit(cards.filter { it.id != id })
    }
    fun duplicate(c: Card) = upsert(c.copy(id = UUID.randomUUID().toString(), title = c.title + " copy", favourite = false))
    fun toggleFav(c: Card) = upsert(c.copy(favourite = !c.favourite))
    fun move(id: String, delta: Int) {
        val i = cards.indexOfFirst { it.id == id }; val j = i + delta
        if (i < 0 || j !in cards.indices) return
        commit(cards.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t })
    }
    fun addFolder(name: String) { if (name.isNotBlank()) { folders = folders + Folder(UUID.randomUUID().toString(), name.trim()); save() } }
    fun setHidePreviewsEnabled(v: Boolean) { hidePreviews = v; prefs.edit().putBoolean("hide", v).apply() }
    fun setTrueBlackEnabled(v: Boolean) { trueBlack = v; prefs.edit().putBoolean("trueBlack", v).apply() }
    fun setSortOrder(v: String) { sortBy = v; prefs.edit().putString("sortBy", v).apply() }
    fun setViewStylePref(v: String) { viewStyle = v; prefs.edit().putString("viewStyle", v).apply() }
    fun setAutoBackupEnabled(v: Boolean) { autoBackup = v; prefs.edit().putBoolean("autoBackup", v).apply(); if (v && backupUri.isNotBlank()) backupNow() }
    fun setBackupUri(uri: Uri?) {
        backupUri = uri?.toString().orEmpty()
        prefs.edit().putString("backupUri", backupUri).apply()
    }
    fun lastBackupText(): String {
        if (lastBackup <= 0L) return "Never"
        return runCatching { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(lastBackup)) }.getOrDefault("Never")
    }
    fun backupNow(): Boolean = backupUri.isNotBlank() && backupToUri(Uri.parse(backupUri), silent = false)
    private fun backupToUri(uri: Uri, silent: Boolean): Boolean = runCatching {
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(toJson().toString(2).toByteArray()) }
            ?: error("no stream")
        lastBackup = System.currentTimeMillis()
        prefs.edit().putLong("lastBackup", lastBackup).apply()
        true
    }.getOrElse { if (!silent) false else false }

    fun sortedCards(): List<Card> = when (sortBy) {
        "newest" -> cards.sortedByDescending { it.created }
        "name" -> cards.sortedBy { it.title.lowercase() }
        "favourites" -> cards.sortedWith(compareByDescending<Card> { it.favourite }.thenByDescending { it.created })
        else -> cards
    }

    fun imageFile(cardId: String, name: String): File = File(ctx.filesDir, "cards/$cardId/$name")

    fun addImageFromUri(cardId: String, uri: Uri): String? = runCatching {
        val dir = File(ctx.filesDir, "cards/$cardId").apply { mkdirs() }
        val name = "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return null
        val scaled = scaleBitmap(bmp, 1600)
        FileOutputStream(File(dir, name)).use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        name
    }.getOrNull()

    fun importPdf(cardId: String, uri: Uri): List<String> = runCatching {
        val dir = File(ctx.filesDir, "cards/$cardId").apply { mkdirs() }
        val pfd: ParcelFileDescriptor = ctx.contentResolver.openFileDescriptor(uri, "r") ?: return emptyList()
        val renderer = PdfRenderer(pfd)
        val out = mutableListOf<String>()
        val maxPages = minOf(renderer.pageCount, 10)
        for (i in 0 until maxPages) {
            val page = renderer.openPage(i)
            val w = (page.width * 2).coerceAtMost(1600)
            val h = (page.height * (w.toFloat() / page.width)).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            val name = "pdf_${System.currentTimeMillis()}_${i}.jpg"
            FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bmp.recycle()
            out += name
        }
        renderer.close(); pfd.close()
        out
    }.getOrDefault(emptyList())

    fun removeImage(cardId: String, name: String) {
        runCatching { imageFile(cardId, name).delete() }
    }

    fun replaceImage(cardId: String, name: String, bmp: Bitmap): Boolean = runCatching {
        val f = imageFile(cardId, name)
        f.parentFile?.mkdirs()
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        true
    }.getOrDefault(false)

    private fun scaleBitmap(src: Bitmap, max: Int): Bitmap {
        val w = src.width; val h = src.height; val m = maxOf(w, h)
        if (m <= max) return src
        val scale = max.toFloat() / m.toFloat()
        return Bitmap.createScaledBitmap(src, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
    }

    fun importJson(text: String): Boolean = runCatching { load(JSONObject(text), merge = true); save() }.isSuccess

    /** Reads an Apple Wallet .pkpass (zip with pass.json). Returns the new card or null. */
    fun importPkPass(bytes: ByteArray): Card? = runCatching {
        var json: JSONObject? = null
        ZipInputStream(bytes.inputStream()).use { z ->
            generateSequence { z.nextEntry }.forEach { if (it.name == "pass.json") json = JSONObject(z.readBytes().decodeToString()) }
        }
        val p = json ?: return null
        val b = p.optJSONArray("barcodes")?.optJSONObject(0) ?: p.optJSONObject("barcode")
        val fmt = when (b?.optString("format")) {
            "PKBarcodeFormatPDF417" -> "PDF_417"; "PKBarcodeFormatAztec" -> "AZTEC"
            "PKBarcodeFormatCode128" -> "CODE_128"; else -> "QR_CODE"
        }
        val card = Card(
            title = p.optString("description", p.optString("organizationName", "Pass")),
            org = p.optString("organizationName"), type = "Ticket", style = 2,
            format = fmt, value = b?.optString("message").orEmpty(),
        )
        upsert(card); card
    }.getOrNull()

    /** Imports cards from an OSS DocumentScanner / OSS Card Wallet backup zip. */
    fun importOssBackup(bytes: ByteArray): Int = runCatching {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { z ->
            generateSequence { z.nextEntry }.forEach { e -> if (!e.isDirectory) entries[e.name] = z.readBytes() }
        }
        // folders.json -> name map
        val folderNames = mutableMapOf<String, String>() // id string -> name
        entries["folders.json"]?.let { b ->
            runCatching {
                val arr = JSONArray(b.decodeToString())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.opt("id")?.toString().orEmpty(); val name = o.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) folderNames[id] = name
                }
            }
        }
        fun isImage(name: String): Boolean {
            val n = name.lowercase()
            return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")
        }
        fun importImagesFor(docId: String, cardId: String): List<String> {
            // images live under data/<docId>/... or near the json
            val prefix = "data/$docId/"
            val candidates = entries.filterKeys { (it.startsWith(prefix) || it.contains("/$docId/")) && isImage(it) }
                .toSortedMap() // stable order
            val dir = File(ctx.filesDir, "cards/$cardId").apply { mkdirs() }
            val out = mutableListOf<String>()
            candidates.values.forEachIndexed { idx, imgBytes ->
                val bmp = runCatching { android.graphics.BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size) }.getOrNull() ?: return@forEachIndexed
                val scaled = scaleBitmap(bmp, 1600)
                val name = "oss_${idx}.jpg"
                runCatching { FileOutputStream(File(dir, name)).use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
                out += name
            }
            return out
        }

        var added = 0
        val handledIds = mutableSetOf<String>()
        entries.filterKeys { it.endsWith("/data.json") || it == "data.json" }.forEach { (path, b) ->
            val o = runCatching { JSONObject(b.decodeToString()) }.getOrNull() ?: return@forEach
            val base = cardFromOssDoc(o, folderNames) ?: return@forEach
            if (cards.any { it.id == base.id } || !handledIds.add(base.id)) return@forEach
            val docId = o.optString("id").ifBlank { path.removeSuffix("/data.json").substringAfterLast('/') }
            val imgs = importImagesFor(docId, base.id)
            val card = if (imgs.isNotEmpty()) base.copy(images = (base.images + imgs).distinct()) else base
            upsert(card); added++
        }
        // Fallback: scan all jsons that look like documents.
        if (added == 0) {
            entries.filterKeys { it.endsWith(".json") && it != "folders.json" && !it.contains("metadata") }.forEach { (path, b) ->
                val o = runCatching { JSONObject(b.decodeToString()) }.getOrNull() ?: return@forEach
                if (!o.has("pages") && !o.has("name")) return@forEach
                val base = cardFromOssDoc(o, folderNames) ?: return@forEach
                if (cards.any { it.id == base.id } || !handledIds.add(base.id)) return@forEach
                val docId = o.optString("id").ifBlank { path.substringBeforeLast('/').substringAfterLast('/') }
                val imgs = importImagesFor(docId, base.id)
                val card = if (imgs.isNotEmpty()) base.copy(images = (base.images + imgs).distinct()) else base
                upsert(card); added++
            }
        }
        added
    }.getOrDefault(0)

    private fun cardFromOssDoc(o: JSONObject, folderNames: Map<String, String>): Card? {
        val name = o.optString("name").ifBlank { o.optString("title") }
        val pages = o.optJSONArray("pages")
        // find first qrcode across pages
        var value = ""; var format = "QR_CODE"
        if (pages != null) {
            outer@ for (i in 0 until pages.length()) {
                val p = pages.optJSONObject(i) ?: continue
                val qrs = p.optJSONArray("qrcode") ?: continue
                for (j in 0 until qrs.length()) {
                    val q = qrs.optJSONObject(j) ?: continue
                    val text = q.optString("text").ifBlank { q.optString("value") }
                    if (text.isNotBlank()) { value = text; format = mapOssFormat(q.optString("format")); break@outer }
                }
            }
        }
        // also accept flat barcode fields
        if (value.isBlank()) {
            value = o.optString("barcodeValue").ifBlank { o.optString("qrcode") }
            if (value.isNotBlank()) format = mapOssFormat(o.optString("barcodeFormat").ifBlank { o.optString("format") })
        }
        val hasPages = (pages?.length() ?: 0) > 0
        if (name.isBlank() && value.isBlank() && !hasPages) return null
        val id = o.optString("id", UUID.randomUUID().toString())
        val extra = o.optJSONObject("extra")
        val org = extra?.optString("org").orEmpty().ifBlank { extra?.optString("organization").orEmpty() }
        val type = extra?.optString("type").orEmpty().ifBlank { "Other" }
        val notes = extra?.optString("notes").orEmpty()
        val expiry = extra?.optString("expiry").orEmpty()
        // map folder id to local folder (create by name if needed)
        val folderIds = o.optJSONArray("folders")
        var folderId = ""
        if (folderIds != null && folderIds.length() > 0) {
            val fid = folderIds.opt(0)?.toString().orEmpty()
            val fname = folderNames[fid]
            if (!fname.isNullOrBlank()) {
                val existing = folders.firstOrNull { it.name.equals(fname, true) }
                folderId = if (existing != null) existing.id else {
                    val nf = Folder(UUID.randomUUID().toString(), fname)
                    folders = folders + nf; nf.id
                }
            }
        }
        return Card(
            id = id, title = name.ifBlank { "Imported card" }, org = org,
            type = if (type in Card.TYPES) type else "Other",
            style = (kotlin.math.abs(id.hashCode()) % Stream.Ways.size),
            format = format, value = value, notes = notes, folderId = folderId,
            favourite = o.optBoolean("favourite", false), expiry = expiry,
            created = o.optLong("createdDate", o.optLong("created", System.currentTimeMillis())),
        )
    }

    private fun mapOssFormat(raw: String): String {
        val f = raw.trim().uppercase().replace('-', '_').replace(' ', '_')
        return when {
            f.isEmpty() -> "QR_CODE"
            f in setOf("QR_CODE", "QRCODE", "QR") -> "QR_CODE"
            f in setOf("CODE_128", "CODE128") -> "CODE_128"
            f in setOf("EAN_13", "EAN13") -> "EAN_13"
            f in setOf("EAN_8", "EAN8") -> "EAN_13" // closest we render; EAN-8 still decodes as EAN_8 name
            f in setOf("UPC_A", "UPCA") -> "UPC_A"
            f in setOf("UPC_E", "UPCE") -> "UPC_A"
            f in setOf("CODE_39", "CODE39") -> "CODE_39"
            f in setOf("PDF_417", "PDF417") -> "PDF_417"
            f in setOf("AZTEC") -> "AZTEC"
            f in setOf("DATA_MATRIX", "DATAMATRIX") -> "DATA_MATRIX"
            f in setOf("ITF") -> "CODE_128"
            f in setOf("CODABAR") -> "CODE_128"
            Card.FORMATS.any { it.first == f } -> f
            else -> "QR_CODE"
        }
    }
}
