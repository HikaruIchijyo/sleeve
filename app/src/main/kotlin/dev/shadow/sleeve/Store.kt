package dev.shadow.sleeve

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipInputStream

/** Local JSON store. No network, no accounts. Same document shape as the Java build. */
class Store(ctx: Context) {
    private val file = File(ctx.filesDir, "sleeve.json")
    private val prefs = ctx.getSharedPreferences("sleeve", Context.MODE_PRIVATE)
    var cards by mutableStateOf(listOf<Card>()); private set
    var folders by mutableStateOf(listOf<Folder>()); private set
    var hidePreviews by mutableStateOf(prefs.getBoolean("hide", false)); private set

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

    private fun save() { runCatching { file.writeText(toJson().toString()) } }
    private fun commit(c: List<Card>) { cards = c; save() }

    fun upsert(c: Card) = commit(if (cards.any { it.id == c.id }) cards.map { if (it.id == c.id) c else it } else listOf(c) + cards)
    fun delete(id: String) = commit(cards.filter { it.id != id })
    fun duplicate(c: Card) = upsert(c.copy(id = UUID.randomUUID().toString(), title = c.title + " copy", favourite = false))
    fun toggleFav(c: Card) = upsert(c.copy(favourite = !c.favourite))
    fun move(id: String, delta: Int) {
        val i = cards.indexOfFirst { it.id == id }; val j = i + delta
        if (i < 0 || j !in cards.indices) return
        commit(cards.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t })
    }
    fun addFolder(name: String) { if (name.isNotBlank()) { folders = folders + Folder(UUID.randomUUID().toString(), name.trim()); save() } }
    fun setHidePreviewsEnabled(v: Boolean) { hidePreviews = v; prefs.edit().putBoolean("hide", v).apply() }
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
}
