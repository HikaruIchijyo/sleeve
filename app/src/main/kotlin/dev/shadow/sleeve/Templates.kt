package dev.shadow.sleeve

/** Ready-made field layouts for common card types. */
data class CardTemplate(
    val name: String,
    val type: String,
    val titleHint: String,
    val fields: List<Field>,
)

object Templates {
    val ALL = listOf(
        CardTemplate(
            "Loyalty", "Loyalty", "Loyalty card",
            listOf(Field("Member number", ""), Field("Tier", ""), Field("Points", "")),
        ),
        CardTemplate(
            "Gym", "Membership", "Gym membership",
            listOf(Field("Member ID", ""), Field("Plan", ""), Field("Valid until", "")),
        ),
        CardTemplate(
            "Insurance", "Membership", "Insurance card",
            listOf(Field("Policy number", ""), Field("Insured person", ""), Field("Group", "")),
        ),
        CardTemplate(
            "Bank", "Membership", "Bank card",
            listOf(Field("IBAN", "", secret = true), Field("Customer number", "", secret = true), Field("Branch", "")),
        ),
        CardTemplate(
            "Transit", "Transit", "Transit pass",
            listOf(Field("Card number", ""), Field("Zone", ""), Field("Valid until", "")),
        ),
        CardTemplate(
            "Gift", "Gift", "Gift card",
            listOf(Field("Card number", ""), Field("PIN", "", secret = true), Field("Balance", "")),
        ),
        CardTemplate(
            "Event", "Ticket", "Event ticket",
            listOf(Field("Seat", ""), Field("Row", ""), Field("Gate", ""), Field("Holder", "")),
        ),
        CardTemplate(
            "ID", "ID", "ID card",
            listOf(Field("Document number", "", secret = true), Field("Date of birth", ""), Field("Nationality", "")),
        ),
        CardTemplate(
            "Vehicle", "Vehicle", "Vehicle registration",
            listOf(Field("Registration", ""), Field("VIN", ""), Field("Make / model", "")),
        ),
        CardTemplate(
            "Passport", "Passport", "Passport",
            listOf(Field("Passport number", "", secret = true), Field("Issued", ""), Field("Expires", ""), Field("Country", "")),
        ),
    )

    fun forName(name: String): CardTemplate? = ALL.firstOrNull { it.name.equals(name, true) }

    /** Applies a template without overwriting values the user already typed. */
    fun apply(card: Card, template: CardTemplate): Card {
        val existing = card.fields.associateBy { it.label.lowercase() }
        val merged = card.fields.toMutableList()
        template.fields.forEach { f ->
            val have = existing[f.label.lowercase()]
            if (have == null) merged += f
        }
        return card.copy(
            type = if (card.type.isBlank() || card.type == "Loyalty") template.type else card.type,
            title = card.title.ifBlank { template.titleHint },
            fields = merged,
        )
    }
}
