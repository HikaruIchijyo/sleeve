package dev.shadow.sleeve

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
fun IconRoundBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, tint: Color = Stream.Text, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).glass(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc }, Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val m = if (selected) Modifier.clip(CircleShape).background(Stream.Lime) else Modifier.glass(CircleShape)
    Box(m.heightIn(min = 40.dp).clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp), Alignment.Center) {
        Text(text, style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = if (selected) Stream.OnLime else Stream.Text)
    }
}

/** The pass: colour way, brand, title and optional barcode foot. Shows front image for ID/photo cards. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PassCard(card: Card, modifier: Modifier = Modifier, foot: Boolean = false, imageFile: java.io.File? = null, onLongClick: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val w = Stream.Ways[card.style.coerceIn(0, 7)]
    val shape = RoundedCornerShape(26.dp)
    val bmp = remember(imageFile?.path, card.id) { imageFile?.takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }.getOrNull() } }
    val desc = buildString {
        append(card.title.ifBlank { card.org.ifBlank { "Pass" } })
        if (card.org.isNotBlank() && card.org != card.title) append(", ").append(card.org)
        if (card.type.isNotBlank()) append(", ").append(card.type)
        card.expiryLabel?.let { append(", ").append(it) }
        if (card.hasBalance) append(", balance ").append(card.balanceText())
    }
    Column(
        modifier.semantics { contentDescription = desc }.clip(shape).then(if (bmp == null) Modifier.background(Brush.linearGradient(listOf(w.a, w.b))) else Modifier.background(Color(0xFF16181D)))
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x0AFFFFFF))), shape)
            .let {
                when {
                    onClick != null || onLongClick != null -> it.combinedClickable(role = Role.Button, onClick = { onClick?.invoke() }, onLongClick = onLongClick)
                    else -> it
                }
            },
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = if (bmp != null) 220.dp else 150.dp)) {
            if (bmp != null) {
                Image(bmp, card.title, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xA6000000), Color(0x1A000000), Color(0x33000000), Color(0xCC000000)))))
            }
            Column(Modifier.matchParentSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(card.org.ifBlank { card.title }, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, color = if (bmp != null) Color.White else w.text)
                        if (bmp != null && card.images.isNotEmpty()) Text("Photo card", color = Color(0xD9FFFFFF), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    }
                    Text(card.type, color = if (bmp != null) Color(0xEEFFFFFF) else w.sub, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                }
                Column {
                    if (card.org.isNotBlank()) Text(card.title, color = if (bmp != null) Color.White else w.text, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                    val sub = when { card.hasCode -> card.formatLabel; card.images.isNotEmpty() -> "${card.images.size} photo${if (card.images.size == 1) "" else "s"}"; else -> "No code" }
                    Text(sub, color = if (bmp != null) Color(0xE6FFFFFF) else w.sub, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    if (card.expiryLabel != null || card.hasBalance) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (card.expiryLabel != null) ExpiryChip(card)
                            if (card.hasBalance) BalanceChip(card)
                        }
                    }
                }
            }
        }
        if (foot && card.hasCode) CodeFoot(card)
    }
}

/** Compact row for list view. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CardRow(card: Card, imageFile: java.io.File? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val w = Stream.Ways[card.style.coerceIn(0, 7)]
    val bmp = remember(imageFile?.path, card.id) { imageFile?.takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }.getOrNull() } }
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(64.dp, 44.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(w.a, w.b))), Alignment.Center) {
            if (bmp != null) Image(bmp, card.title, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(card.title.ifBlank { card.org }, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = Stream.Text)
            Text((card.org.takeIf { it.isNotBlank() && it != card.title } ?: card.type) + if (card.hasCode) " · ${card.formatLabel}" else "", style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = Stream.Muted)
        }
        Text("›", color = Stream.Muted, style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
    }
}

/** Codes always sit on white with a quiet zone. */
@Composable
fun CodeFoot(card: Card, modifier: Modifier = Modifier) {
    val format = card.displayFormat
    val value = card.displayValue
    val sq = format == "QR_CODE" || format == "AZTEC" || format == "DATA_MATRIX"
    val d = LocalDensity.current
    val wPx = with(d) { 320.dp.roundToPx() }; val hPx = with(d) { (if (sq) 320 else 130).dp.roundToPx() }
    val img = remember(value, format) { Barcode.render(value, format, wPx, hPx) }
    val invertFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        )))
    }
    Box(modifier.fillMaxWidth().background(Color.White).padding(16.dp), Alignment.Center) {
        if (img != null) Image(
            img, "${card.formatLabel} code for ${card.title}",
            Modifier.height(if (sq) 220.dp else 110.dp).fillMaxWidth()
                .graphicsLayer(
                    rotationZ = card.codeRotate.toFloat(),
                    scaleX = card.codeScale,
                    scaleY = card.codeScale,
                ),
            contentScale = ContentScale.Fit,
            colorFilter = if (card.codeInvert) invertFilter else null,
        )
        else Text("This code can't be drawn", color = Color.Black, textAlign = TextAlign.Center)
    }
}

/** Small status chip for cards that are expired or running out. */
@Composable
fun ExpiryChip(card: Card, modifier: Modifier = Modifier) {
    val label = card.expiryLabel ?: return
    val bg = if (card.isExpired) Stream.Coral else Color(0xFFFFC24A)
    Box(modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp), Alignment.Center) {
        Text(label, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = Color(0xFF14150F))
    }
}

/** Balance pill for gift/store cards, coral when it is below the threshold. */
@Composable
fun BalanceChip(card: Card, low: Boolean = false, modifier: Modifier = Modifier) {
    if (!card.hasBalance) return
    val bg = if (low) Stream.Coral else Color(0xCCFFFFFF)
    Box(modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp), Alignment.Center) {
        Text(card.balanceText(), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = Color(0xFF14150F))
    }
}

/** Check circle drawn over a card while the wallet is in selection mode. */
@Composable
fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(30.dp).clip(CircleShape)
            .background(if (selected) Stream.Lime else Color(0xB3000000))
            .border(1.5.dp, if (selected) Stream.Lime else Color(0xCCFFFFFF), CircleShape)
            .semantics { contentDescription = if (selected) "Selected" else "Not selected" },
        Alignment.Center,
    ) { if (selected) Text("✓", color = Stream.OnLime, style = androidx.compose.material3.MaterialTheme.typography.titleMedium) }
}

@Composable
fun Dock(onWallet: () -> Unit, onAdd: () -> Unit, onSettings: () -> Unit, current: String, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(bottom = 18.dp).glass(CircleShape, strong = true).padding(8.dp),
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
