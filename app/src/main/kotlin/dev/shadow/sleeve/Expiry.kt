package dev.shadow.sleeve

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Expiry helpers shared by cards, the wallet screen and the home-screen widget.
 * Dates are stored as free text, so parsing is deliberately forgiving.
 */
object Expiry {
    const val SOON_DAYS = 14

    private val PATTERNS = listOf(
        "yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy", "dd.MM.yyyy", "MM/yyyy", "MM/yy",
        "MMM yyyy", "dd MMM yyyy", "yyyy/MM/dd", "yyyy-MM", "MM-yyyy",
    )

    /** Parses a stored expiry string into a calendar, or null when it isn't a date. */
    fun parse(raw: String): Calendar? {
        val s = raw.trim()
        if (s.isBlank()) return null
        // A bare year means "end of that year".
        if (s.matches(Regex("\\d{4}"))) {
            val y = s.toIntOrNull() ?: return null
            return Calendar.getInstance().apply {
                clear(); set(Calendar.YEAR, y); set(Calendar.MONTH, Calendar.DECEMBER)
                set(Calendar.DAY_OF_MONTH, 31)
            }
        }
        for (p in PATTERNS) {
            val d = runCatching {
                SimpleDateFormat(p, Locale.US).apply { isLenient = false }.parse(s)
            }.getOrNull() ?: continue
            val cal = Calendar.getInstance().apply { time = d }
            val year = cal.get(Calendar.YEAR)
            if (year !in 1990..2100) continue
            // Month-only formats point at the end of the month.
            if (p == "MM/yyyy" || p == "MM-yyyy" || p == "yyyy-MM" || p == "MMM yyyy") {
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            }
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            return cal
        }
        return null
    }

    fun daysUntil(raw: String): Int? {
        val target = parse(raw) ?: return null
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val diff = target.timeInMillis - today.timeInMillis
        return (diff.toDouble() / 86_400_000.0).roundToInt()
    }

    fun isExpired(raw: String): Boolean {
        val d = daysUntil(raw) ?: return false
        return d < 0
    }

    fun isSoon(raw: String): Boolean {
        val d = daysUntil(raw) ?: return false
        return d in 0..SOON_DAYS
    }

    /** Short chip label, or null when the card is comfortably in date. */
    fun label(raw: String): String? {
        val d = daysUntil(raw) ?: return null
        return when {
            d < 0 -> "Expired"
            d == 0 -> "Expires today"
            d == 1 -> "Expires tomorrow"
            d <= SOON_DAYS -> "Expires in $d days"
            else -> null
        }
    }

    /** Label for a parsed date, used by the widget and reminder. */
    fun format(raw: String): String {
        val cal = parse(raw) ?: return raw
        return runCatching { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time) }
            .getOrDefault(raw)
    }
}
