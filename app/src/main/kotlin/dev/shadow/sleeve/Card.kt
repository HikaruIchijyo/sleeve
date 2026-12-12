package dev.shadow.sleeve

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Field(val label: String, val value: String)
data class Folder(val id: String, val name: String)

data class Card(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "", val org: String = "", val type: String = "Loyalty",
    val style: Int = 0, val format: String = "QR_CODE", val value: String = "",
    val notes: String = "", val folderId: String = "", val favourite: Boolean = false,
    val expiry: String = "", val created: Long = System.currentTimeMillis(),
    val fields: List<Field> = emptyList(),
    val images: List<String> = emptyList(),
    val frontMode: String = "default", // default | photo | color
) {
    val formatLabel get() = FORMATS.firstOrNull { it.first == format }?.second ?: "Code"
    val hasCode get() = value.isNotBlank()
    fun matches(q: String): Boolean {
        val blob = buildString {
            append("$title $org $type $notes $value ")
            fields.forEach { append("${it.label} ${it.value} ") }
        }
        return blob.contains(q, ignoreCase = true)
    }

    fun toJson() = JSONObject().apply {
        put("id", id); put("title", title); put("org", org); put("type", type); put("style", style)
        put("barcodeFormat", format); put("barcodeValue", value); put("notes", notes)
        put("folderId", folderId); put("favourite", favourite); put("expiry", expiry); put("created", created)
        put("fields", JSONArray().also { a -> fields.forEach { a.put(JSONObject().put("label", it.label).put("value", it.value)) } })
        put("images", JSONArray().also { a -> images.forEach { a.put(it) } })
        put("frontMode", frontMode)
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
            return Card(
                id = o.optString("id", UUID.randomUUID().toString()), title = o.optString("title"),
                org = o.optString("org"), type = o.optString("type", "Loyalty"), style = o.optInt("style"),
                format = o.optString("barcodeFormat", "QR_CODE"), value = o.optString("barcodeValue"),
                notes = o.optString("notes"), folderId = o.optString("folderId"),
                favourite = o.optBoolean("favourite"), expiry = o.optString("expiry"),
                created = o.optLong("created", System.currentTimeMillis()),
                fields = (0 until (fl?.length() ?: 0)).mapNotNull { fl?.optJSONObject(it) }
                    .map { Field(it.optString("label"), it.optString("value")) },
                images = (0 until (imgs?.length() ?: 0)).mapNotNull { imgs?.optString(it) }.filter { it.isNotBlank() },
                frontMode = o.optString("frontMode", "default"),
            )
        }
    }
}
