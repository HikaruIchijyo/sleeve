package dev.shadow.sleeve

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun Pill(text: String, primary: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val m = if (primary) modifier.clip(CircleShape).background(Stream.Lime) else modifier.glass(CircleShape)
    Box(m.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 22.dp), Alignment.Center) {
        Text(text, style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = if (primary) Stream.OnLime else Stream.Text)
    }
}

@Composable
fun RoundBtn(glyph: String, desc: String, tint: Color = Stream.Text, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).glass(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc }, Alignment.Center) {
        Text(glyph, color = tint, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val m = if (selected) Modifier.clip(CircleShape).background(Stream.Lime) else Modifier.glass(CircleShape)
    Box(m.heightIn(min = 40.dp).clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp), Alignment.Center) {
        Text(text, style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = if (selected) Stream.OnLime else Stream.Text)
    }
}

/** The pass: colour way, brand, title and optional barcode foot. */
@Composable
fun PassCard(card: Card, modifier: Modifier = Modifier, foot: Boolean = false, onClick: (() -> Unit)? = null) {
    val w = Stream.Ways[card.style.coerceIn(0, 7)]
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.clip(shape).background(Brush.linearGradient(listOf(w.a, w.b)))
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x0AFFFFFF))), shape)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it },
    ) {
        Column(Modifier.padding(20.dp).fillMaxWidth().heightIn(min = 150.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(card.org.ifBlank { card.title }, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, color = w.text)
                Text(card.type, color = w.sub, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            }
            Column {
                if (card.org.isNotBlank()) Text(card.title, color = w.text, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                Text(if (card.hasCode) card.formatLabel else "No code", color = w.sub, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            }
        }
        if (foot && card.hasCode) CodeFoot(card)
    }
}

/** Codes always sit on white with a quiet zone. */
@Composable
fun CodeFoot(card: Card, modifier: Modifier = Modifier) {
    val sq = card.format == "QR_CODE" || card.format == "AZTEC" || card.format == "DATA_MATRIX"
    val d = LocalDensity.current
    val wPx = with(d) { 320.dp.roundToPx() }; val hPx = with(d) { (if (sq) 320 else 130).dp.roundToPx() }
    val img = remember(card.value, card.format) { Barcode.render(card.value, card.format, wPx, hPx) }
    Box(modifier.fillMaxWidth().background(Color.White).padding(16.dp), Alignment.Center) {
        if (img != null) Image(img, "${card.formatLabel} code for ${card.title}", Modifier.height(if (sq) 220.dp else 110.dp).fillMaxWidth(), contentScale = ContentScale.Fit)
        else Text("This code can't be drawn", color = Color.Black, textAlign = TextAlign.Center)
    }
}

@Composable
fun Dock(onWallet: () -> Unit, onAdd: () -> Unit, onSettings: () -> Unit, current: String, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(bottom = 18.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFF20252B), Color(0xF0181A1F))))
            .border(1.dp, Color(0x26FFFFFF), CircleShape).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DockItem("▤", "Wallet", current == "wallet", onWallet)
        DockItem("＋", "Add card", false, onAdd, accent = true)
        DockItem("⚙", "Settings", current == "settings", onSettings)
    }
}

@Composable
private fun DockItem(glyph: String, desc: String, on: Boolean, onClick: () -> Unit, accent: Boolean = false) {
    val bg = when { on -> Stream.Lime; accent -> Stream.Text; else -> Color.Transparent }
    Box(Modifier.size(54.dp).clip(CircleShape).background(bg).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc }, Alignment.Center) {
        Text(glyph, color = if (on || accent) Stream.OnLime else Stream.Muted, style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
    }
}
