package dev.shadow.sleeve

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: opens Sleeve; subtitle shows the next card to expire. */
class SleeveTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = "Sleeve"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notification)
        if (Build.VERSION.SDK_INT >= 29) {
            val next = Store(applicationContext).liveCards()
                .filter { it.expiry.isNotBlank() }
                .minByOrNull { Expiry.daysUntil(it.expiry) ?: Int.MAX_VALUE }
            tile.subtitle = when {
                next == null -> "No cards"
                Expiry.isExpired(next.expiry) -> "${next.title}: expired"
                else -> "${next.title}: ${Expiry.label(next.expiry) ?: Expiry.format(next.expiry)}"
            }
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
