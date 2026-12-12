package dev.shadow.sleeve

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Home-screen widget: shows the code of a favourite card, or the next card
 * that expires. Dependency-free (no Glance) so the CI build stays light.
 */
class SleeveWidget : AppWidgetProvider() {

    companion object {
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, SleeveWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id -> mgr.updateAppWidget(id, build(ctx)) }
        }

        private fun build(ctx: Context): RemoteViews {
            val views = RemoteViews(ctx.packageName, R.layout.widget_sleeve)
            val store = Store(ctx)
            val live = store.liveCards()
            val card = live.firstOrNull { it.favourite && it.hasCode }
                ?: live.filter { it.expiry.isNotBlank() && it.hasCode }
                    .sortedBy { Expiry.daysUntil(it.expiry) ?: Int.MAX_VALUE }
                    .firstOrNull()
                ?: live.firstOrNull()

            val open = PendingIntent.getActivity(
                ctx, 0,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            if (card == null) {
                views.setTextViewText(R.id.widget_title, "No cards yet")
                views.setTextViewText(R.id.widget_sub, "Open Sleeve to add your first pass")
                views.setViewVisibility(R.id.widget_code, android.view.View.GONE)
            } else {
                views.setTextViewText(R.id.widget_title, card.title.ifBlank { "Sleeve card" })
                val bits = buildList {
                    if (card.org.isNotBlank()) add(card.org)
                    val label = Expiry.label(card.expiry)
                    if (label != null) add(label) else if (card.expiry.isNotBlank()) add("Until " + Expiry.format(card.expiry))
                    if (card.hasBalance) add(card.balanceText())
                }
                views.setTextViewText(R.id.widget_sub, bits.joinToString(" · ").ifBlank { "Tap to open" })
                val bmp = if (card.hasCode) Barcode.renderBitmap(card.value, card.displayFormat, 640, if (card.displayFormat in setOf("QR_CODE", "AZTEC", "DATA_MATRIX")) 640 else 320) else null
                if (bmp != null) {
                    views.setViewVisibility(R.id.widget_code, android.view.View.VISIBLE)
                    views.setImageViewBitmap(R.id.widget_code, bmp)
                } else if (card.images.isNotEmpty()) {
                    val f = store.imageFile(card.id, card.images.first())
                    val img = android.graphics.BitmapFactory.decodeFile(f.path)
                    if (img != null) {
                        views.setViewVisibility(R.id.widget_code, android.view.View.VISIBLE)
                        views.setImageViewBitmap(R.id.widget_code, img)
                    } else views.setViewVisibility(R.id.widget_code, android.view.View.GONE)
                } else views.setViewVisibility(R.id.widget_code, android.view.View.GONE)
                val cardIntent = PendingIntent.getActivity(
                    ctx, 1,
                    Intent(ctx, MainActivity::class.java)
                        .setAction(MainActivity.ACTION_OPEN_CARD)
                        .putExtra(MainActivity.EXTRA_CARD_ID, card.id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_root, cardIntent)
            }
            views.setOnClickPendingIntent(R.id.widget_open, open)
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, build(context)) }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        refresh(context)
    }
}
