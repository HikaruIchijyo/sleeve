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
    private val formats = listOf("yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy", "dd.MM.yyyy", "MM/yy", "MM/yyyy", "MMM yyyy", "dd MMM yyyy")

    fun check(ctx: Context, cards: List<Card>) {
        val prefs = ctx.getSharedPreferences("sleeve", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("expiryReminder", true)) return
        val now = Calendar.getInstance()
        val soon = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 14) }.timeInMillis
        val today = startOfDay(now.timeInMillis)
        val due = cards.mapNotNull { c ->
            val d = parseDate(c.expiry) ?: return@mapNotNull null
            val ms = startOfDay(d)
            val days = ((ms - today) / 86400000L).toInt()
            if (days <= 14) c to days else null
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
        for (f in formats) {
            val d = runCatching {
                val sdf = SimpleDateFormat(f, Locale.US); sdf.isLenient = false; sdf.parse(s)
            }.getOrNull()
            if (d != null) {
                // For month/year formats, treat as end of month.
                if (f == "MM/yy" || f == "MM/yyyy" || f == "MMM yyyy") {
                    val cal = Calendar.getInstance().apply { time = d; set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH)) }
                    return cal.timeInMillis
                }
                return d.time
            }
        }
        return null
    }

    private fun startOfDay(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
