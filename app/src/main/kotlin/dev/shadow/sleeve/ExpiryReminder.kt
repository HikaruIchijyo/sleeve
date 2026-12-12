package dev.shadow.sleeve

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object ExpiryReminder {
    private const val CH = "expiry_reminders"
    private val formats = listOf("yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy", "dd.MM.yyyy", "MM/yyyy", "MM/yy", "MMM yyyy", "dd MMM yyyy", "yyyy/MM/dd", "yyyy-MM", "MM-yyyy", "yyyy")

    fun check(ctx: Context, cards: List<Card>) {
        val prefs = ctx.getSharedPreferences("sleeve", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("expiryReminder", true)) return
        val now = Calendar.getInstance()
        val today = startOfDay(now.timeInMillis)
        val due = cards.mapNotNull { c ->
            val d = parseDate(c.expiry) ?: return@mapNotNull null
            val ms = startOfDay(d)
            val days = ((ms - today) / 86400000L).toInt()
            if (days in -365..14) c to days else null
        }
        if (due.isEmpty()) return
        val key = due.sortedBy { it.second }.joinToString("|") { it.first.id + ":" + it.second }
        if (prefs.getString("expiryNotified", "") == key) return
        prefs.edit().putString("expiryNotified", key).apply()

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CH, "Card expiry reminders", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val title = if (due.size == 1) "Card expiring soon" else "${due.size} cards expiring soon"
        val text = due.take(4).joinToString(", ") { (c, days) ->
            c.title + when { days < 0 -> " (expired)"; days == 0 -> " (today)"; days == 1 -> " (1 day)"; else -> " ($days days)" }
        }
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { nm.notify(1001, n) }
    }

    private fun parseDate(raw: String): Long? {
        val s = raw.trim()
        if (s.isBlank()) return null
        // Plain 4-digit year like "2036"
        if (s.matches(Regex("\\d{4}"))) {
            val y = s.toIntOrNull() ?: return null
            if (y !in 1990..2100) return null
            return Calendar.getInstance().apply { clear(); set(Calendar.YEAR, y); set(Calendar.MONTH, Calendar.DECEMBER); set(Calendar.DAY_OF_MONTH, 31) }.timeInMillis
        }
        for (f in formats) {
            val d = runCatching {
                val sdf = SimpleDateFormat(f, Locale.US); sdf.isLenient = false; sdf.parse(s)
            }.getOrNull() ?: continue
            val cal = Calendar.getInstance().apply { time = d }
            val year = cal.get(Calendar.YEAR)
            // Guard against bad 2-digit year parsing (e.g. "2036" misread).
            if (year !in 1990..2100) continue
            // Sanity: parsed text should round-trip closely for numeric formats.
            if (f == "MM/yy" && !s.matches(Regex("\\d{1,2}/\\d{2}"))) continue
            if (f == "MM/yyyy" && !s.matches(Regex("\\d{1,2}/\\d{4}"))) continue
            if (f == "MM-yyyy" && !s.matches(Regex("\\d{1,2}-\\d{4}"))) continue
            if (f == "yyyy-MM" && !s.matches(Regex("\\d{4}-\\d{2}"))) continue
            if (f == "yyyy") continue // handled above
            if (f == "MM/yy" || f == "MM/yyyy" || f == "MMM yyyy" || f == "MM-yyyy" || f == "yyyy-MM") {
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                return cal.timeInMillis
            }
            return cal.timeInMillis
        }
        return null
    }

    private fun startOfDay(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
