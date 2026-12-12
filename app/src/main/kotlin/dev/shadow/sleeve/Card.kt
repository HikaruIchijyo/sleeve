package dev.shadow.sleeve

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Field(val label: String, val value: String)
data class Folder(val id: String, val name: String)
data class CodeEntry(val format: String, val value: String) {
    fun label(): String = Card.FORMATS.firstOrNull { it.first == format }?.second ?: format.replace('_', ' ')
}

data class Card(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "", val org: String = "", val type: String = "Loyalty",
    val style: Int = 0, val format: String = "QR_CODE", val value: String = "",
    val notes: String = "", val folderId: String = "", val favourite: Boolean = false,
    val expiry: String = "", val created: Long = System.currentTimeMillis(),
    val fields: List<Field> = emptyList(),
    val images: List<String> = emptyList(),
    val frontMode: String = "default", // default | photo | color
    val codes: List<CodeEntry> = emptyList(),
) {
    val allCodes: List<CodeEntry> get() {
        val base = codes.filter { it.value.isNotBlank() }
        if (base.isNotEmpty()) return base.distinctBy { it.format + "|" + it.value }
        return if (value.isNotBlank()) listOf(CodeEntry(format, value)) else emptyList()
    }
    val primaryCode: CodeEntry? get() = allCodes.firstOrNull()
    val formatLabel get() = (primaryCode?.format ?: format).let { f -> FORMATS.firstOrNull { it.first == f }?.second ?: f.replace('_', ' ') }
    val hasCode get() = primaryCode != null
    val displayValue get() = primaryCode?.value ?: value
    val displayFormat get() = primaryCode?.format ?: format

    fun withPrimaryCode(entry: CodeEntry?): Card {
        if (entry == null) return copy(value = "", format = "QR_CODE", codes = emptyList())
        val merged = (listOf(entry) + allCodes).distinctBy { it.format + "|" + it.value }
        return copy(value = entry.value, format = entry.format, codes = merged)
    }
    fun withCodes(entries: List<CodeEntry>, primary: CodeEntry? = entries.firstOrNull()): Card {
        val clean = entries.filter { it.value.isNotBlank() }.distinctBy { it.format + "|" + it.value }
        val p = primary ?: clean.firstOrNull()
        return copy(value = p?.value ?: "", format = p?.format ?: "QR_CODE", codes = clean)
    }
    fun addCodes(entries: List<CodeEntry>): Card {
        val merged = (allCodes + entries.filter { it.value.isNotBlank() }).distinctBy { it.format + "|" + it.value }
        val p = primaryCode ?: merged.firstOrNull()
        return copy(value = p?.value ?: "", format = p?.format ?: "QR_CODE", codes = merged)
    }

    fun matches(q: String): Boolean {
        val blob = buildString {
            append("$title $org $type $notes $value ")
            allCodes.forEach { append("${it.format} ${it.value} ") }
            fields.forEach { append("${it.label} ${it.value} ") }
        }
        return blob.contains(q, ignoreCase = true)
    }

    fun toJson() = JSONObject().apply {
        put("id", id); put("title", title); put("org", org); put("type", type); put("style", style)
        put("barcodeFormat", displayFormat); put("barcodeValue", displayValue); put("notes", notes)
        put("folderId", folderId); put("favourite", favourite); put("expiry", expiry); put("created", created)
        put("fields", JSONArray().also { a -> fields.forEach { a.put(JSONObject().put("label", it.label).put("value", it.value)) } })
        put("images", JSONArray().also { a -> images.forEach { a.put(it) } })
        put("frontMode", frontMode)
        put("codes", JSONArray().also { a -> allCodes.forEach { a.put(JSONObject().put("format", it.format).put("value", it.value)) } })
    }

    companion object {
        val TYPES = listOf("Loyalty", "Gift", "Ticket", "Boarding", "Membership", "Transit", "ID", "Vehicle", "Passport", "Other")
        val FORMATS = listOf(
            "QR_CODE" to "QR", "CODE_128" to "Code 128", "EAN_13" to "EAN-13", "CODE_39" to "Code 39",
            "PDF_417" to "PDF417", "AZTEC" to "Aztec", "DATA_MATRIX" to "Data Matrix", "UPC_A" to "UPC-A",
        )

        fun fromJson(o: JSONObject): Card {
            val fl = o.optJSONArray("fields")
            val imgs = o.optJSONArray("images")
            val codeArr = o.optJSONArray("codes")
            val parsedCodes = (0 until (codeArr?.length() ?: 0)).mapNotNull { codeArr?.optJSONObject(it) }
                .map { CodeEntry(it.optString("format", "QR_CODE"), it.optString("value")) }
                .filter { it.value.isNotBlank() }
            val value = o.optString("barcodeValue")
            val format = o.optString("barcodeFormat", "QR_CODE")
            val finalCodes = when {
                parsedCodes.isNotEmpty() -> parsedCodes
                value.isNotBlank() -> listOf(CodeEntry(format, value))
                else -> emptyList()
            }
            return Card(
                id = o.optString("id", UUID.randomUUID().toString()), title = o.optString("title"),
                org = o.optString("org"), type = o.optString("type", "Loyalty"), style = o.optInt("style"),
                format = finalCodes.firstOrNull()?.format ?: format,
                value = finalCodes.firstOrNull()?.value ?: value,
                notes = o.optString("notes"), folderId = o.optString("folderId"),
                favourite = o.optBoolean("favourite"), expiry = o.optString("expiry"),
                created = o.optLong("created", System.currentTimeMillis()),
                fields = (0 until (fl?.length() ?: 0)).mapNotNull { fl?.optJSONObject(it) }
                    .map { Field(it.optString("label"), it.optString("value")) },
                images = (0 until (imgs?.length() ?: 0)).mapNotNull { imgs?.optString(it) }.filter { it.isNotBlank() },
                frontMode = o.optString("frontMode", "default"),
                codes = finalCodes,
            )
        }
    }
}
