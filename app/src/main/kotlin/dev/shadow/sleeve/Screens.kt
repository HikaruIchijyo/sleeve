package dev.shadow.sleeve

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory

private val T: Typography @Composable get() = MaterialTheme.typography

@Composable
fun GlassField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true) {
    Column(modifier.fillMaxWidth()) {
        Text(label, style = T.bodySmall, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        BasicTextField(
            value, onChange, singleLine = singleLine, textStyle = T.bodyLarge, cursorBrush = SolidColor(Stream.Lime),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

@Composable
fun WalletScreen(store: Store, onOpen: (Card) -> Unit) {
    var q by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var newFolder by remember { mutableStateOf(false) }
    var moveCard by remember { mutableStateOf<Card?>(null) }
    val list = store.sortedCards().filter {
        (filter == "all" || (filter == "fav" && it.favourite) || it.folderId == filter) && (q.isBlank() || it.matches(q))
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("Sleeve", style = T.bodySmall); Text("Your passes", style = T.displaySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("stack" to "▥", "cards" to "▢", "grid" to "▦", "list" to "≡").forEach { (k, g) ->
                    val on = store.viewStyle == k
                    Box(Modifier.size(38.dp).clip(CircleShape).then(if (on) Modifier.background(Stream.Lime) else Modifier.glass(CircleShape)).clickable { store.setViewStylePref(k) }, Alignment.Center) {
                        Text(g, color = if (on) Stream.OnLime else Stream.Muted, style = T.labelLarge)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        BasicTextField(
            q, { q = it }, singleLine = true, textStyle = T.bodyLarge, cursorBrush = SolidColor(Stream.Lime),
            modifier = Modifier.fillMaxWidth().glass(CircleShape).padding(horizontal = 20.dp, vertical = 14.dp),
            decorationBox = { inner -> Box { if (q.isEmpty()) Text("Search passes, places, codes", style = T.bodySmall); inner() } },
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("All", filter == "all") { filter = "all" }
            Chip("Favourites", filter == "fav") { filter = "fav" }
            store.folders.forEach { f -> Chip(f.name, filter == f.id) { filter = f.id } }
            Chip("+ Folder", false) { newFolder = true }
        }
        Spacer(Modifier.height(16.dp))
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = 120.dp), Alignment.Center) {
                Text(if (store.cards.isEmpty()) "No passes yet. Tap + to add your first card." else "Nothing matches. Try another search.", style = T.bodySmall)
            }
        } else LazyColumn(contentPadding = PaddingValues(bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(if (store.viewStyle == "grid") 10.dp else 12.dp)) {
            when (store.viewStyle) {
                "stack" -> {
                    item(key = "stack") {
                        val peek = 84.dp
                        val cardH = 220.dp
                        val totalH = cardH + peek * (list.size - 1).coerceAtLeast(0)
                        Box(Modifier.fillMaxWidth().height(totalH)) {
                            list.forEachIndexed { idx, c ->
                                Box(Modifier.fillMaxWidth().padding(top = peek * idx)) {
                                    PassCard(c, Modifier.fillMaxWidth(), imageFile = store.frontImageFile(c), onLongClick = { moveCard = c }) { onOpen(c) }
                                }
                            }
                        }
                    }
                }
                "grid" -> {
                    val rows = list.chunked(2)
                    itemsIndexed(rows, key = { _, row -> row.joinToString("|") { it.id } }) { _, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { c ->
                                PassCard(c, Modifier.weight(1f), imageFile = store.frontImageFile(c), onLongClick = { moveCard = c }) { onOpen(c) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                "list" -> {
                    itemsIndexed(list, key = { _, c -> c.id }) { _, c ->
                        CardRow(c, store.frontImageFile(c), onLongClick = { moveCard = c }) { onOpen(c) }
                    }
                }
                else -> {
                    itemsIndexed(list, key = { _, c -> c.id }) { _, c ->
                        PassCard(c, Modifier.fillMaxWidth(), imageFile = store.frontImageFile(c), onLongClick = { moveCard = c }) { onOpen(c) }
                    }
                }
            }
        }
    }
    if (newFolder) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false }, containerColor = Color(0xFF1B1E24),
            title = { Text("New folder", style = T.titleLarge) },
            text = { GlassField("Name", name, { name = it }) },
            confirmButton = { TextButton({ store.addFolder(name); newFolder = false }) { Text("Create", color = Stream.Lime) } },
            dismissButton = { TextButton({ newFolder = false }) { Text("Cancel", color = Stream.Muted) } },
        )
    }
    val mc = moveCard
    if (mc != null) {
        AlertDialog(
            onDismissRequest = { moveCard = null }, containerColor = Color(0xFF1B1E24),
            title = { Text("Move card", style = T.titleLarge) },
            text = { Text("Move ${mc.title} up or down in the list. (Card order will switch to Manual.)", style = T.bodyMedium) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ store.move(mc.id, -1); moveCard = null }) { Text("Move up", color = Stream.Lime) }
                    TextButton({ store.move(mc.id, 1); moveCard = null }) { Text("Move down", color = Stream.Lime) }
                }
            },
            dismissButton = { TextButton({ moveCard = null }) { Text("Cancel", color = Stream.Muted) } }
        )
    }
}


private data class CodePickState(val title: String, val found: List<Barcode.Scanned>, val onPick: (Barcode.Scanned) -> Unit, val onKeepAll: (() -> Unit)? = null, val onCancel: () -> Unit)

@Composable
private fun CodePickDialog(state: CodePickState) {
    AlertDialog(
        onDismissRequest = state.onCancel,
        containerColor = Color(0xFF1B1E24),
        title = { Text(state.title, style = T.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Found ${state.found.size} codes. Select one, keep all, or cancel.", style = T.bodySmall)
                state.found.forEach { s ->
                    Column(Modifier.fillMaxWidth().glass().clickable { state.onPick(s) }.padding(12.dp)) {
                        Text(s.format.replace('_', ' '), style = T.labelLarge, color = Stream.Lime)
                        Text(s.value, style = T.bodySmall)
                    }
                }
            }
        },
        confirmButton = { if (state.onKeepAll != null) TextButton({ state.onKeepAll.invoke() }) { Text("Keep all", color = Stream.Lime) } },
        dismissButton = { TextButton(state.onCancel) { Text("Cancel", color = Stream.Muted) } }
    )
}

private fun applyScans(current: Card, found: List<Barcode.Scanned>, keepAll: Boolean = false, pick: Barcode.Scanned? = null): Pair<Card, String> {
    val entries = found.map { CodeEntry(it.format, it.value) }.distinctBy { it.format + "|" + it.value }
    if (entries.isEmpty()) return current to "No QR/barcode found."
    if (keepAll && entries.size > 1) return current.addCodes(entries) to "Added ${entries.size} codes."
    val chosen = pick?.let { CodeEntry(it.format, it.value) } ?: entries.first()
    val next = if (keepAll) current.addCodes(entries).withPrimaryCode(chosen) else current.withPrimaryCode(chosen)
    return next to if (entries.size == 1) "Code detected (${chosen.label()})." else "Selected ${chosen.label()} code."
}
@Composable
fun DetailScreen(card: Card, store: Store, onBack: () -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current; val view = LocalView.current
    val scope = rememberCoroutineScope()
    var big by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    var photoVer by remember { mutableIntStateOf(0) }
    var actionMsg by remember { mutableStateOf("") }
    var codePick by remember { mutableStateOf<CodePickState?>(null) }
    var scanBusy by remember { mutableStateOf(false) }

    fun runDetect(force: Boolean = false) {
        if (card.images.isEmpty() || scanBusy) return
        scanBusy = true
        scope.launch {
            val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                card.images.flatMap { store.decodeImageCodes(card.id, it) }.distinctBy { it.format + "|" + it.value }
            }
            scanBusy = false
            when {
                found.isEmpty() -> actionMsg = "No QR/barcode found. Open a photo and crop to the code area, or enter it manually."
                found.size == 1 -> { val r = applyScans(card, found); store.upsert(r.first); actionMsg = r.second }
                else -> codePick = CodePickState(
                    title = "${found.size} codes detected",
                    found = found,
                    onPick = { s -> val r = applyScans(card, found, pick = s); store.upsert(r.first); actionMsg = r.second; codePick = null },
                    onKeepAll = { val r = applyScans(card, found, keepAll = true); store.upsert(r.first); actionMsg = r.second; codePick = null },
                    onCancel = { codePick = null }
                )
            }
        }
    }

    LaunchedEffect(card.id, card.images.size, card.value) {
        if (card.value.isBlank() && card.images.isNotEmpty()) runDetect(force = false)
    }
    // Optional brightness boost + keep-awake while a card is on screen.
    DisposableEffect(store.cardBrightness) {
        val win = (ctx as Activity).window
        val old = win.attributes.screenBrightness
        val target = when (store.cardBrightness) { "off" -> null; "low" -> 0.75f; "high" -> 1f; else -> 0.85f }
        if (target != null) win.attributes = win.attributes.also { it.screenBrightness = target }
        view.keepScreenOn = true
        onDispose { win.attributes = win.attributes.also { it.screenBrightness = old }; view.keepScreenOn = false }
    }
    BackHandler(big || viewPhoto != null) { if (big) big = false else viewPhoto = null }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 40.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            RoundBtn("‹", "Back", onClick = onBack)
            RoundBtn(if (card.favourite) "♥" else "♡", "Toggle favourite", if (card.favourite) Stream.Lime else Stream.Text) { store.toggleFav(card) }
        }
        Spacer(Modifier.height(20.dp))
        PassCard(card, Modifier.fillMaxWidth(), foot = false, imageFile = store.frontImageFile(card))

        if (card.images.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (card.images.size == 2) "Front & back" else "Photos / documents", style = T.titleMedium)
                if (card.images.size == 2) {
                    card.images.forEachIndexed { idx, name ->
                        val bmp = remember(name, card.id, photoVer) { runCatching { BitmapFactory.decodeFile(store.imageFile(card.id, name).path)?.asImageBitmap() }.getOrNull() }
                        if (bmp != null) {
                            Text(if (idx == 0) "Front" else "Back", style = T.bodySmall)
                            Image(bmp, if (idx == 0) "Front of ${card.title}" else "Back of ${card.title}", Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { viewPhoto = name }, contentScale = ContentScale.FillWidth)
                        }
                    }
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        card.images.forEach { name ->
                            val bmp = remember(name, card.id, photoVer) { runCatching { BitmapFactory.decodeFile(store.imageFile(card.id, name).path)?.asImageBitmap() }.getOrNull() }
                            if (bmp != null) {
                                Image(bmp, "Card photo", Modifier.height(220.dp).clip(RoundedCornerShape(16.dp)).clickable { viewPhoto = name }, contentScale = ContentScale.Fit)
                            }
                        }
                    }
                }
                if (card.hasCode) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Code from card", style = T.bodySmall)
                        Text("${card.allCodes.size} code${if (card.allCodes.size == 1) "" else "s"}", style = T.bodySmall, color = Stream.Lime)
                    }
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).clickable { big = true }) { CodeFoot(card) }
                    Text(card.value, style = T.bodySmall)
                    if (card.allCodes.size > 1) {
                        Text("All detected codes (tap to make primary)", style = T.bodySmall)
                        card.allCodes.forEach { entry ->
                            val selected = entry.value == card.displayValue && entry.format == card.displayFormat
                            Column(Modifier.fillMaxWidth().glass().clickable { store.upsert(card.withPrimaryCode(entry)); actionMsg = "Primary code: ${entry.label()}" }.padding(10.dp)) {
                                Text((if (selected) "• " else "") + entry.label(), style = T.labelLarge, color = if (selected) Stream.Lime else Stream.Text)
                                Text(entry.value, style = T.bodySmall)
                            }
                        }
                    }
                } else {
                    Text("No code detected (image saved).", style = T.bodySmall, color = Stream.Muted)
                }
            }
        }

        if (card.hasCode && card.images.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Code", style = T.titleMedium)
                    Text(card.formatLabel, style = T.bodySmall)
                }
                Box(Modifier.clip(RoundedCornerShape(18.dp)).clickable { big = true }) { CodeFoot(card) }
                Text(card.value, style = T.bodyMedium)
                if (card.allCodes.size > 1) {
                    card.allCodes.forEach { entry ->
                        val selected = entry.value == card.displayValue && entry.format == card.displayFormat
                        Row(Modifier.fillMaxWidth().glass().clickable { store.upsert(card.withPrimaryCode(entry)) }.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(entry.label(), color = if (selected) Stream.Lime else Stream.Text, style = T.bodySmall)
                            Text(entry.value.take(28), style = T.bodySmall)
                        }
                    }
                }
                Text("Tap the code to show it full screen for scanning.", style = T.bodySmall)
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Type", style = T.bodySmall); Text(card.type, style = T.bodyMedium) }
            if (card.expiry.isNotBlank()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Expires", style = T.bodySmall); Text(card.expiry, style = T.bodyMedium) }
            if (card.hasCode) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Number", style = T.bodySmall); Text(card.value, style = T.bodyMedium) }
            card.fields.forEach { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(it.label, style = T.bodySmall); Text(it.value, style = T.bodyMedium) } }
            if (card.notes.isNotBlank()) Text(card.notes, style = T.bodyMedium)
        }
        Spacer(Modifier.height(18.dp))
        var showShare by remember { mutableStateOf(false) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Edit", onClick = onEdit)
            if (card.hasCode) Pill("Copy number", false) {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", card.displayValue))
                actionMsg = "Number copied"
            }
            Pill("Share", false) { showShare = true }
            if (card.images.isNotEmpty()) Pill(if (scanBusy) "Detecting..." else "Re-detect code", false) { runDetect(force = true) }
            Pill("Duplicate", false) { store.duplicate(card); onBack() }
            Pill("Move up", false) { actionMsg = if (store.move(card.id, -1)) "Moved up" else "Already at top" }
            Pill("Move down", false) { actionMsg = if (store.move(card.id, 1)) "Moved down" else "Already at bottom" }
            Pill("Delete", false) { confirm = true }
        }
        if (actionMsg.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(actionMsg, style = T.bodySmall, color = Stream.Lime) }
        if (showShare) AlertDialog(
            onDismissRequest = { showShare = false }, containerColor = Color(0xFF1B1E24),
            title = { Text("Share card", style = T.titleLarge) },
            text = { Text("Share this card as text, image, or PDF.", style = T.bodyMedium) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ showShare = false; shareCardText(ctx, card) }) { Text("Text", color = Stream.Lime) }
                    TextButton({ showShare = false; shareCardImage(ctx, store, card) }) { Text("Image", color = Stream.Lime) }
                    TextButton({ showShare = false; shareCardPdf(ctx, store, card) }) { Text("PDF", color = Stream.Lime) }
                }
            },
            dismissButton = { TextButton({ showShare = false }) { Text("Cancel", color = Stream.Muted) } }
        )
    }
    val pick = codePick
    if (pick != null) CodePickDialog(pick)
    val photoName = viewPhoto
    if (photoName != null) {
        val f = store.imageFile(card.id, photoName)
        PhotoViewer(
            file = f,
            canEdit = true,
            onClose = { viewPhoto = null },
            onDetectCode = { bmp ->
                scope.launch {
                    val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Barcode.decodeAll(bmp) }
                    if (found.isEmpty()) {
                        actionMsg = "No code found in selected area. Adjust crop tighter around the code."
                    } else if (found.size == 1) {
                        val r = applyScans(card, found); store.upsert(r.first); actionMsg = r.second; viewPhoto = null
                    } else {
                        codePick = CodePickState(
                            title = "${found.size} codes detected in crop",
                            found = found,
                            onPick = { s -> val r = applyScans(card, found, pick = s); store.upsert(r.first); actionMsg = r.second; codePick = null; viewPhoto = null },
                            onKeepAll = { val r = applyScans(card, found, keepAll = true); store.upsert(r.first); actionMsg = r.second; codePick = null; viewPhoto = null },
                            onCancel = { codePick = null }
                        )
                    }
                }
            },
            onSave = { bmp ->
                store.replaceImage(card.id, photoName, bmp); photoVer++; viewPhoto = null
                // re-detect after crop/save from viewer
                val found = store.decodeImageCodes(card.id, photoName)
                if (found.isEmpty()) actionMsg = "No code detected in cropped photo. Try cropping tighter or enter manually."
                else if (found.size == 1) { val r = applyScans(card, found); store.upsert(r.first); actionMsg = r.second }
                else codePick = CodePickState(
                    title = "${found.size} codes detected",
                    found = found,
                    onPick = { s -> val r = applyScans(card, found, pick = s); store.upsert(r.first); actionMsg = r.second; codePick = null },
                    onKeepAll = { val r = applyScans(card, found, keepAll = true); store.upsert(r.first); actionMsg = r.second; codePick = null },
                    onCancel = { codePick = null }
                )
            }
        )
    }
    if (big) Box(Modifier.fillMaxSize().background(Color.White).clickable { big = false }, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CodeFoot(card, Modifier.fillMaxWidth().padding(24.dp))
            Text(card.value, color = Color.Black, style = T.bodyLarge)
            Text("Tap to close", color = Color.Gray, style = T.bodySmall, modifier = Modifier.padding(top = 10.dp))
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, containerColor = Color(0xFF1B1E24),
        title = { Text("Delete ${card.title}?", style = T.titleLarge) }, text = { Text("This removes it from this device.", style = T.bodyMedium) },
        confirmButton = { TextButton({ store.delete(card.id); confirm = false; onBack() }) { Text("Delete", color = Stream.Coral) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Keep", color = Stream.Muted) } },
    )
}

@Composable
fun EditorScreen(initial: Card?, store: Store, onClose: () -> Unit) {
    var c by remember { mutableStateOf(initial ?: Card(title = "", org = "")) }
    val err = Barcode.validate(c.value, c.format)
    val canSave = c.title.isNotBlank() && err.isEmpty()
    val ctx = LocalContext.current
    var imgMsg by remember { mutableStateOf("") }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    var photoVer by remember { mutableIntStateOf(0) }
    var showManualCode by remember { mutableStateOf(c.value.isNotBlank()) }
    var pendingCrop by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    var codePick by remember { mutableStateOf<CodePickState?>(null) }
    var scanBusy by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    fun applyFound(found: List<Barcode.Scanned>, sourceLabel: String) {
        when {
            found.isEmpty() -> imgMsg = "No code detected (image saved). Crop the code area or enter manually."
            found.size == 1 -> { val r = applyScans(c, found); c = r.first; imgMsg = r.second }
            else -> codePick = CodePickState(
                title = "${found.size} codes detected",
                found = found,
                onPick = { s -> val r = applyScans(c, found, pick = s); c = r.first; imgMsg = r.second; codePick = null },
                onKeepAll = { val r = applyScans(c, found, keepAll = true); c = r.first; imgMsg = r.second; codePick = null },
                onCancel = { codePick = null; imgMsg = "Code selection canceled. You can crop & retry or enter manually." }
            )
        }
    }

    fun detectFromCurrentImages(force: Boolean = false) {
        if (c.images.isEmpty() || scanBusy) return
        scanBusy = true
        scope.launch {
            val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                c.images.flatMap { store.decodeImageCodes(c.id, it) }.distinctBy { it.format + "|" + it.value }
            }
            scanBusy = false
            applyFound(found, "photos")
        }
    }

    LaunchedEffect(c.id, c.images.size, c.value) {
        if (c.value.isBlank() && c.images.isNotEmpty()) detectFromCurrentImages(force = false)
    }

    val addPhotos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val added = uris.mapNotNull { uri -> store.addImageFromUri(c.id, uri) }
        if (added.isNotEmpty()) {
            c = c.copy(images = c.images + added)
            val found = added.flatMap { store.decodeImageCodes(c.id, it) }.distinctBy { it.format + "|" + it.value }
            if (found.isEmpty()) imgMsg = "Added ${added.size} photo(s). No code detected (image saved). Crop the code area or enter manually."
            else applyFound(found, "photos")
        }
    }
    val addPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val added = store.importPdf(c.id, uri)
            if (added.isNotEmpty()) {
                c = c.copy(images = c.images + added)
                val found = added.flatMap { store.decodeImageCodes(c.id, it) }.distinctBy { it.format + "|" + it.value }
                if (found.isEmpty()) imgMsg = "Imported ${added.size} page(s). No code detected (image saved). Crop the code area or enter manually."
                else applyFound(found, "PDF")
            } else imgMsg = "Couldn't read that PDF."
        }
    }

    val pick = codePick
    if (pick != null) { CodePickDialog(pick); /* keep editor visible behind */ }

    val photoName = viewPhoto
    if (photoName != null) {
        BackHandler { viewPhoto = null }
        val f = store.imageFile(c.id, photoName)
        PhotoViewer(
            file = f,
            canEdit = true,
            onClose = { viewPhoto = null },
            onDetectCode = { bmp ->
                scope.launch {
                    val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Barcode.decodeAll(bmp) }
                    if (found.isEmpty()) imgMsg = "No code found in selected area. Adjust crop tighter around the code."
                    else { applyFound(found, "cropped area"); viewPhoto = null }
                }
            },
            onSave = { bmp ->
                store.replaceImage(c.id, photoName, bmp); photoVer++; viewPhoto = null
                val found = store.decodeImageCodes(c.id, photoName)
                if (found.isEmpty()) imgMsg = "No code detected in cropped photo. Try cropping tighter or enter manually."
                else applyFound(found, "cropped photo")
            }
        )
        return
    }

    val cropBmp = pendingCrop
    if (cropBmp != null) {
        CropEditor(
            source = cropBmp,
            title = "Crop photo",
            confirmLabel = "Save",
            startInEdit = true,
            showAdjust = true,
            onClose = { runCatching { cropBmp.recycle() }; pendingCrop = null },
            onDetectCode = { out ->
                scope.launch {
                    val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Barcode.decodeAll(out) }
                    if (found.isEmpty()) imgMsg = "No code found in selected area. Adjust crop and try Detect code again."
                    else applyFound(found, "camera crop")
                }
            },
            onConfirm = { out ->
                val dir = java.io.File(ctx.filesDir, "cards/${c.id}").apply { mkdirs() }
                val name = "cam_${System.currentTimeMillis()}.jpg"
                val saved = runCatching { java.io.FileOutputStream(java.io.File(dir, name)).use { out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }; true }.getOrDefault(false)
                if (saved) {
                    c = c.copy(images = c.images + name)
                    val found = runCatching { Barcode.decodeAll(out) }.getOrDefault(emptyList())
                    if (found.isEmpty()) imgMsg = "Photo saved. No code detected (image saved). Crop the code area or enter manually."
                    else applyFound(found, "camera")
                } else imgMsg = "Couldn't save that photo"
                runCatching { if (out !== cropBmp) out.recycle() }
                runCatching { cropBmp.recycle() }
                pendingCrop = null
            }
        )
        return
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            RoundBtn("‹", "Back", onClick = onClose)
            Text(if (initial == null) "New pass" else "Edit pass", style = T.titleLarge)
            Spacer(Modifier.size(46.dp))
        }
        PassCard(c.copy(title = c.title.ifBlank { "Card name" }), foot = false)
        GlassField("Name", c.title, { c = c.copy(title = it) })
        GlassField("Organisation", c.org, { c = c.copy(org = it) })
        Text("Colour way", style = T.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Stream.Ways.forEachIndexed { i, w ->
                val m = Modifier.size(40.dp).clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(w.a, w.b)))
                    .let { if (c.style == i) it.border(2.dp, Stream.Text, CircleShape) else it }
                    .clickable { c = c.copy(style = i) }
                Box(m) { }
            }
        }
        Text("Type", style = T.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Card.TYPES.forEach { Chip(it, c.type == it) { c = c.copy(type = it) } } }

        if (store.folders.isNotEmpty()) {
            Text("Folder", style = T.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("None", c.folderId.isEmpty()) { c = c.copy(folderId = "") }
                store.folders.forEach { f -> Chip(f.name, c.folderId == f.id) { c = c.copy(folderId = f.id) } }
            }
        }
        var showExpiryPicker by remember { mutableStateOf(false) }
        Text("Expiry (optional)", style = T.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(if (c.expiry.isBlank()) "Pick date" else c.expiry, false) { showExpiryPicker = true }
            if (c.expiry.isNotBlank()) Pill("Clear", false) { c = c.copy(expiry = "") }
        }
        if (showExpiryPicker) {
            ExpiryPickerDialog(
                initial = c.expiry,
                onDismiss = { showExpiryPicker = false },
                onPick = { ms -> c = c.copy(expiry = formatExpiryMillis(ms)); showExpiryPicker = false }
            )
        }

        Text("Photos / documents", style = T.bodySmall)
        Text("Add a photo or PDF. Sleeve auto-detects QR/barcodes from the image.", style = T.bodySmall)
        Text("Front view", style = T.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("default" to "Default", "photo" to "Photo", "color" to "Color card").forEach { (k, label) ->
                Chip(label, c.frontMode == k) { c = c.copy(frontMode = k) }
            }
        }
        Text("Choose whether this card shows its photo or a colorful blank card on the home screen.", style = T.bodySmall)
        val cameraUri = remember { mutableStateOf<Uri?>(null) }
        val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val uri = cameraUri.value
            if (ok && uri != null) {
                val bmp = runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
                if (bmp != null) {
                    val auto = runCatching { autoCropBitmap(bmp) }.getOrDefault(bmp)
                    if (auto !== bmp) runCatching { bmp.recycle() }
                    pendingCrop = auto
                } else imgMsg = "Couldn't read that photo"
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Camera", false) {
                val dir = java.io.File(ctx.cacheDir, "camera").apply { mkdirs() }
                val f = java.io.File(dir, "capture_${System.currentTimeMillis()}.jpg")
                val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                cameraUri.value = uri
                takePhoto.launch(uri)
            }
            Pill("Photo", false) { addPhotos.launch(arrayOf("image/*")) }
            Pill("PDF", false) { addPdf.launch(arrayOf("application/pdf")) }
            if (c.images.isNotEmpty()) Pill(if (scanBusy) "Detecting..." else "Re-detect code", false) { detectFromCurrentImages(force = true) }
            if (c.images.isNotEmpty()) Pill("Enter manually", false) { showManualCode = true }
        }
        if (c.images.isNotEmpty()) {
            Text("Tap photo to view/crop. Use arrows to reorder (front/back).", style = T.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                c.images.forEachIndexed { idx, name ->
                    val bmp = remember(name, c.id, photoVer) { runCatching { BitmapFactory.decodeFile(store.imageFile(c.id, name).path)?.asImageBitmap() }.getOrNull() }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(110.dp, 76.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF)).clickable { viewPhoto = name }) {
                            if (bmp != null) Image(bmp, "Card photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp).clip(CircleShape).background(Color(0xCC000000)).clickable {
                                store.removeImage(c.id, name); c = c.copy(images = c.images.filterNot { it == name })
                            }, Alignment.Center) { Text("×", color = Color.White, style = T.bodySmall) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (idx > 0) Text("‹", color = Stream.Muted, modifier = Modifier.clickable {
                                val m = c.images.toMutableList(); val t = m[idx - 1]; m[idx - 1] = m[idx]; m[idx] = t; c = c.copy(images = m)
                            }.padding(horizontal = 6.dp, vertical = 2.dp), style = T.bodySmall)
                            Text(if (idx == 0) "Front" else if (idx == 1 && c.images.size == 2) "Back" else "${idx + 1}", color = Stream.Muted, style = T.bodySmall)
                            if (idx < c.images.lastIndex) Text("›", color = Stream.Muted, modifier = Modifier.clickable {
                                val m = c.images.toMutableList(); val t = m[idx + 1]; m[idx + 1] = m[idx]; m[idx] = t; c = c.copy(images = m)
                            }.padding(horizontal = 6.dp, vertical = 2.dp), style = T.bodySmall)
                        }
                        if (idx > 0) Text("Set front", color = Stream.Lime, style = T.bodySmall, modifier = Modifier.clickable {
                            val m = c.images.toMutableList(); val item = m.removeAt(idx); m.add(0, item); c = c.copy(images = m)
                        }.padding(top = 2.dp))
                    }
                }
            }
        }
        if (imgMsg.isNotEmpty()) Text(imgMsg, color = if (imgMsg.contains("No code") || imgMsg.contains("Couldn't") || imgMsg.contains("canceled")) Stream.Muted else Stream.Lime, style = T.bodySmall)
        if (c.allCodes.isNotEmpty()) {
            Text("Detected codes", style = T.bodySmall)
            c.allCodes.forEach { entry ->
                val selected = entry.value == c.displayValue && entry.format == c.displayFormat
                Row(Modifier.fillMaxWidth().glass().clickable { c = c.withPrimaryCode(entry) }.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(entry.label(), color = if (selected) Stream.Lime else Stream.Text, style = T.labelLarge); Text(entry.value, style = T.bodySmall) }
                    if (selected) Text("Primary", color = Stream.Lime, style = T.bodySmall)
                }
            }
        }

        // Manual code (optional, hidden by default)
        Row(Modifier.fillMaxWidth().glass().clickable { showManualCode = !showManualCode }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Manual code (optional)", style = T.titleMedium)
                Text(if (c.value.isBlank()) "Add barcode/QR value manually" else "Code: ${c.formatLabel} · ${c.value.take(28)}${if (c.value.length > 28) "…" else ""}", style = T.bodySmall)
            }
            Text(if (showManualCode) "▲" else "▼", color = Stream.Muted)
        }
        if (showManualCode) {
            Text("Code format", style = T.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Card.FORMATS.forEach { (k, l) -> Chip(l, c.format == k) { c = c.copy(format = k) } } }
            GlassField("Code value", c.value, { c = c.copy(value = it) })
            if (err.isNotEmpty()) Text(err, color = Stream.Coral, style = T.bodySmall)
        }

        GlassField("Notes", c.notes, { c = c.copy(notes = it) }, singleLine = false)
        Pill(if (canSave) "Save pass" else "Add a name to save", primary = canSave, modifier = Modifier.fillMaxWidth()) { if (canSave) { store.upsert(c); onClose() } }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = T.titleMedium, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, style = T.titleMedium); Text(subtitle, style = T.bodySmall) }
        trailing()
    }
}

@Composable
private fun SettingsCategoryRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().glass().clickable(onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, style = T.titleMedium); Text(subtitle, style = T.bodySmall) }
        Text("›", color = Stream.Muted, style = T.titleLarge)
    }
}

@Composable
fun SettingsHomeScreen(onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 22.dp).padding(bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(16.dp))
        Text("Settings", style = T.displaySmall)
        Text("Everything stays on this device. No account, no network.", style = T.bodySmall)
        Spacer(Modifier.height(4.dp))
        SettingsCategoryRow("Appearance", "Theme, view style, and card order") { onOpen("appearance") }
        SettingsCategoryRow("Security", "Privacy and screen protection") { onOpen("security") }
        SettingsCategoryRow("Backup", "Manual/auto backup, folder, encryption, import") { onOpen("backup") }
        SettingsCategoryRow("About", "Version, credits, and project info") { onOpen("about") }
    }
}

@Composable
private fun SettingsTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundBtn("‹", "Back", onClick = onBack)
        Text(title, style = T.titleLarge, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
fun SettingsCategoryScreen(cat: String, store: Store, onImported: (String?) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    var pendingImportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPreview by remember { mutableStateOf<Store.BackupPreview?>(null) }
    var passwordInput by remember { mutableStateOf(store.backupPassword) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var passwordDialogMode by remember { mutableStateOf("import") } // import | set
    var showExportPreview by remember { mutableStateOf(false) }
    var pendingExportUri by remember { mutableStateOf<Uri?>(null) }

    fun doImport(bytes: ByteArray, password: String = "") {
        val rep = store.importBackupBytes(bytes, merge = store.importMerge, password = password)
        msg = when {
            rep.found == -1 -> "Password required for encrypted backup."
            rep.added > 0 && rep.updated > 0 -> "Imported ${rep.added}, updated ${rep.updated} card(s)."
            rep.added > 0 -> "Imported ${rep.added} card(s)." + if (rep.skipped > 0) " Skipped ${rep.skipped} duplicate(s)." else ""
            rep.updated > 0 -> "Updated ${rep.updated} card(s)."
            rep.skipped > 0 -> "Nothing new: ${rep.skipped} card(s) already imported. Turn off merge to replace duplicates."
            rep.found > 0 -> "Import finished."
            else -> "That file isn't a supported Sleeve/OSS backup or .pkpass."
        }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            pendingExportUri = uri
            showExportPreview = true
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull()
            if (bytes == null) { msg = "Couldn't read that file"; return@rememberLauncherForActivityResult }
            val preview = store.previewBackupBytes(bytes)
            if (preview == null) { msg = "That file isn't a supported backup."; return@rememberLauncherForActivityResult }
            pendingImportBytes = bytes
            pendingPreview = preview
            if (preview.needsPassword) {
                passwordInput = store.backupPassword
                passwordDialogMode = "import"
                showPasswordDialog = true
            }
        }
    }
    val pickAutoBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            store.setBackupFolderUri(null)
            store.setBackupUri(uri)
            store.setAutoBackupEnabled(true)
            msg = if (store.backupNow()) "Auto backup enabled (file)" else "Auto backup enabled, but first backup failed"
        }
    }
    val pickAutoBackupFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            store.setBackupUri(null)
            store.setBackupFolderUri(uri)
            store.setAutoBackupEnabled(true)
            msg = if (store.backupNow()) "Auto backup enabled (folder)" else "Auto backup enabled, but first backup failed"
        }
    }

    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false; if (passwordDialogMode == "import") { pendingImportBytes = null; pendingPreview = null } },
            confirmButton = { TextButton(onClick = {
                if (passwordDialogMode == "import") {
                    val bytes = pendingImportBytes
                    if (bytes != null) {
                        val preview = store.previewBackupBytes(bytes, passwordInput)
                        if (preview?.needsPassword == true) {
                            msg = "Wrong password or invalid encrypted backup."
                            pendingImportBytes = null; pendingPreview = null; showPasswordDialog = false
                        } else {
                            pendingPreview = preview
                            showPasswordDialog = false
                        }
                    } else showPasswordDialog = false
                } else {
                    store.setBackupPasswordValue(passwordInput)
                    showPasswordDialog = false
                    msg = "Backup password saved"
                }
            }) { Text("OK", color = Stream.Lime) } },
            dismissButton = { TextButton(onClick = { showPasswordDialog = false; if (passwordDialogMode == "import") { pendingImportBytes = null; pendingPreview = null } }) { Text("Cancel", color = Stream.Muted) } },
            title = { Text(if (passwordDialogMode == "import") "Encrypted backup" else "Backup password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (passwordDialogMode == "import") "Enter the password for this backup." else "This password is used to encrypt and decrypt Sleeve backups.", style = T.bodySmall)
                    OutlinedTextField(passwordInput, { passwordInput = it }, label = { Text("Password") }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                }
            }
        )
    }

    val preview = pendingPreview
    val importBytes = pendingImportBytes
    if (preview != null && importBytes != null && !preview.needsPassword && !showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { pendingImportBytes = null; pendingPreview = null },
            confirmButton = { TextButton(onClick = {
                doImport(importBytes, passwordInput)
                pendingImportBytes = null; pendingPreview = null
            }) { Text("Import", color = Stream.Lime) } },
            dismissButton = { TextButton(onClick = { pendingImportBytes = null; pendingPreview = null }) { Text("Cancel", color = Stream.Muted) } },
            title = { Text("Import preview", style = T.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Type: ${preview.kind}", style = T.bodyMedium)
                    Text("Cards found: ${preview.cards}", style = T.bodyMedium)
                    Text("Images/files: ${preview.images}", style = T.bodyMedium)
                    Text("Encrypted: ${if (preview.encrypted) "Yes" else "No"}", style = T.bodyMedium)
                    Text(if (store.importMerge) "Mode: Merge (keep existing, add new)" else "Mode: Replace duplicates by ID", style = T.bodySmall)
                }
            }
        )
    }

    if (showExportPreview) {
        val imgCount = store.cards.sumOf { it.images.size }
        AlertDialog(
            onDismissRequest = { showExportPreview = false; pendingExportUri = null },
            confirmButton = { TextButton(onClick = {
                val uri = pendingExportUri
                showExportPreview = false; pendingExportUri = null
                if (uri != null) msg = runCatching {
                    ctx.contentResolver.openOutputStream(uri)!!.use { it.write(store.exportBytes()) }
                    "Backup exported"
                }.getOrElse { "Couldn't save the backup" }
            }) { Text("Export", color = Stream.Lime) } },
            dismissButton = { TextButton(onClick = { showExportPreview = false; pendingExportUri = null }) { Text("Cancel", color = Stream.Muted) } },
            title = { Text("Export preview", style = T.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Cards: ${store.cards.size}", style = T.bodyMedium)
                    Text("Images/files: $imgCount", style = T.bodyMedium)
                    Text("Encrypted: ${if (store.backupEncrypted) "Yes (AES-256-GCM)" + if (store.backupPassword.isNotBlank()) " + password" else " (built-in key)" else "No"}", style = T.bodyMedium)
                    Text(if (store.backupEncrypted) "Format: Encrypted Sleeve backup (includes images)" else "Format: ZIP backup (includes images)", style = T.bodySmall)
                }
            }
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 22.dp).padding(bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(8.dp))
        SettingsTopBar(when (cat) { "appearance" -> "Appearance"; "security" -> "Security"; "backup" -> "Backup"; else -> "About" }, onBack)
        Text(when (cat) {
            "appearance" -> "Make Sleeve look the way you want."
            "security" -> "Control what Sleeve shows outside the app."
            "backup" -> "Keep your cards safe with manual or automatic backups."
            else -> "Sleeve, offline and private."
        }, style = T.bodySmall)

        when (cat) {
            "appearance" -> {
                Section("Display") {
                    SettingRow("True black", "Use a pure black background for AMOLED screens.") {
                        Switch(store.trueBlack, { store.setTrueBlackEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                }
                Section("Cards") {
                    Text("View style", style = T.titleMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("stack" to "Stack", "cards" to "Cards", "grid" to "Grid", "list" to "List").forEach { (k, label) ->
                            Chip(label, store.viewStyle == k) { store.setViewStylePref(k) }
                        }
                    }
                    Text("Card order", style = T.titleMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("manual" to "Manual", "newest" to "Newest", "name" to "Name", "favourites" to "Favourites").forEach { (k, label) ->
                            Chip(label, store.sortBy == k) { store.setSortOrder(k) }
                        }
                    }
                    Text("Brightness when opening a card", style = T.titleMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("off" to "Off", "low" to "Low", "medium" to "Medium", "high" to "High").forEach { (k, label) ->
                            Chip(label, store.cardBrightness == k) { store.setCardBrightnessPref(k) }
                        }
                    }
                    Text("Turn off or lower brightness for night use.", style = T.bodySmall)
                    SettingRow("Show photos on cards", "Show the card photo on the home screen. Turn off for a clean colorful card look.") {
                        Switch(store.showCardImages, { store.setShowCardImagesEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                }
                Section("Reminders") {
                    SettingRow("Expiry reminders", "Get a local reminder when a card is expiring soon.") {
                        Switch(store.expiryReminder, { store.setExpiryReminderEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                    Text("Sleeve checks expiry dates on-device and shows a local notification.", style = T.bodySmall)
                }
            }
            "security" -> {
                Section("Privacy") {
                    SettingRow("Hide app previews", "Block screenshots and hide the recents thumbnail.") {
                        Switch(store.hidePreviews, { store.setHidePreviewsEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                }
                Section("Notes") {
                    Text("Sleeve stores cards only on this device. There are no accounts, no cloud sync, and no network access.", style = T.bodySmall)
                }
            }
            "backup" -> {
                Section("Automatic backup") {
                    SettingRow("Auto backup", "Save a backup after changes to your selected file or folder.") {
                        Switch(store.autoBackup, { on ->
                            if (on && !store.hasBackupTarget()) { pickAutoBackupFolder.launch(null) } else store.setAutoBackupEnabled(on)
                        }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                    Text("Backup location", style = T.titleMedium)
                    val loc = when {
                        store.backupFolderUri.isNotBlank() -> "Folder: " + store.backupFolderUri.substringAfterLast('/').substringAfterLast("%2F").substringAfterLast("%3A").ifBlank { "Selected folder" }
                        store.backupUri.isNotBlank() -> "File: " + store.backupUri.substringAfterLast('/').substringAfterLast("%2F").ifBlank { "Selected file" }
                        else -> "No backup location selected."
                    }
                    Text(loc, style = T.bodySmall)
                    Text("Last backup: ${store.lastBackupText()}", style = T.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Folder", false, Modifier.weight(1f)) { pickAutoBackupFolder.launch(null) }
                        Pill("File", false, Modifier.weight(1f)) { pickAutoBackupFile.launch("sleeve-backup.zip") }
                        Pill("Backup now", false, Modifier.weight(1f)) { msg = if (store.backupNow()) "Backup saved" else "Choose a backup folder or file first" }
                    }
                }
                Section("Manual backup") {
                    Text("Export or import a Sleeve backup (includes card images). Encrypted by default. You can also import old JSON/ZIP backups, .pkpass files, and OSS Card Wallet backups.", style = T.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Export", false, Modifier.weight(1f)) { export.launch(if (store.backupEncrypted) "sleeve-backup-encrypted.zip" else "sleeve-backup.zip") }
                        Pill("Import", false, Modifier.weight(1f)) { import.launch(arrayOf("*/*")) }
                    }
                }
                Section("Import options") {
                    SettingRow("Merge imports", "Keep existing cards and add new ones. Turn off to replace cards with the same ID.") {
                        Switch(store.importMerge, { store.setImportMergeEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                }
                Section("Maintenance") {
                    var showDup by remember { mutableStateOf(false) }
                    var dupSummary by remember { mutableStateOf("") }
                    Text("Find duplicate cards or duplicate images stored in Sleeve.", style = T.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Find duplicates", false) {
                            val r = store.duplicateReport()
                            dupSummary = "Cards: ${r.cardGroups.size} group(s), images: ${r.imageGroups.size} group(s)"
                            showDup = true
                        }
                    }
                    if (dupSummary.isNotEmpty()) Text(dupSummary, style = T.bodySmall)
                    if (showDup) {
                        val r = store.duplicateReport()
                        AlertDialog(
                            onDismissRequest = { showDup = false }, containerColor = Color(0xFF1B1E24),
                            title = { Text("Duplicate cleanup", style = T.titleLarge) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Exact card duplicates: ${r.exactCardGroups.size} group(s).", style = T.bodyMedium)
                                    Text("Possible duplicates (review only): ${r.possibleCardGroups.size} group(s).", style = T.bodySmall, color = Stream.Muted)
                                    Text("Duplicate images: ${r.imageGroups.size} group(s).", style = T.bodySmall, color = Stream.Muted)
                                    val lines = (r.exactCardGroups.take(2).map { "Exact: " + it.joinToString { c -> c.title } } + r.possibleCardGroups.take(2).map { "Possible: " + it.joinToString { c -> c.title } } + r.imageGroups.take(2).map { "Images: " + it.joinToString { (c, n) -> "${c.title}/$n" } })
                                    if (lines.isNotEmpty()) Text(lines.joinToString("\n"), style = T.bodySmall, color = Stream.Muted)
                                    @Composable fun Action(label: String, desc: String, color: Color, onClick: () -> Unit) {
                                        Column(Modifier.fillMaxWidth().glass().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
                                            Text(label, style = T.bodyMedium, color = color)
                                            Text(desc, style = T.bodySmall)
                                        }
                                    }
                                    Action("Merge exact duplicates", "Only cards with the same code value/format are auto-merged.", Stream.Lime) {
                                        val n = store.mergeDuplicateCards(); msg = if (n > 0) "Merged $n exact duplicate card(s)." else "No exact duplicate cards to merge."; dupSummary = ""; showDup = false
                                    }
                                    Action("Remove exact duplicates", "Keep the first exact copy and delete the rest.", Stream.Coral) {
                                        val n = store.clearDuplicateCards(); msg = if (n > 0) "Removed $n exact duplicate card(s)." else "No exact duplicate cards to remove."; dupSummary = ""; showDup = false
                                    }
                                    Action("Remove duplicate images", "Delete repeated image files (same content hash).", Stream.Lime) {
                                        val n = store.removeDuplicateImages(); msg = if (n > 0) "Removed $n duplicate image(s)." else "No duplicate images to remove."; dupSummary = ""; showDup = false
                                    }
                                    if (r.possibleCardGroups.isNotEmpty()) Text("Possible duplicates are not auto-removed. Open cards and review them manually.", style = T.bodySmall)
                                }
                            },
                            confirmButton = {},
                            dismissButton = { TextButton({ showDup = false }) { Text("Leave as is", color = Stream.Muted) } }
                        )
                    }
                }
                Section("Encryption") {
                    SettingRow("Encrypt backups", "Encrypt exported/auto backups by default (AES-256-GCM).") {
                        Switch(store.backupEncrypted, { store.setBackupEncryptedEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                    SettingRow("Password protection (optional)", if (store.backupPassword.isBlank()) "Add an extra password. Without it, backups use built-in Sleeve encryption." else "A password is set. You will need it to restore encrypted backups.") {
                        Pill(if (store.backupPassword.isBlank()) "Set password" else "Change password", false) { passwordDialogMode = "set"; passwordInput = store.backupPassword; showPasswordDialog = true }
                    }
                    if (store.backupPassword.isNotBlank()) {
                        Pill("Remove password", false) { store.setBackupPasswordValue(""); msg = "Backup password removed. Built-in encryption stays on." }
                    }
                    Text("Backups are encrypted by default. Add a password for extra protection when sharing or storing backups.", style = T.bodySmall)
                }
                if (msg.isNotEmpty()) Text(msg, color = Stream.Lime, style = T.bodyMedium)
            }
            else -> {
                Section("Sleeve") {
                    Text("Sleeve", style = T.titleLarge)
                    Text("Version 0.1.18", style = T.bodyMedium)
                    Text("A modern card wallet for passes, loyalty cards, tickets and IDs. Your data stays on this device.", style = T.bodySmall)
                }
                Section("Credits") {
                    Text("Inspired by OSS-DocumentScanner Card Wallet by Martin Guillon / Akylas. Clean rewrite; supports backup import.", style = T.bodySmall)
                    Text("Sleeve rework by HikaruIchijyo.", style = T.bodySmall)
                }
            }
        }
    }
}

private fun shareCardText(ctx: Context, card: Card) {
    val text = buildString {
        appendLine(card.title)
        if (card.org.isNotBlank()) appendLine(card.org)
        appendLine("Type: ${card.type}")
        if (card.value.isNotBlank()) appendLine("Code (${card.formatLabel}): ${card.value}")
        if (card.expiry.isNotBlank()) appendLine("Expiry: ${card.expiry}")
        if (card.notes.isNotBlank()) { appendLine(); appendLine(card.notes) }
    }.trim()
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, card.title)
    ctx.startActivity(Intent.createChooser(i, "Share card"))
}

private fun shareCardImage(ctx: Context, store: Store, card: Card) {
    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
    val out = java.io.File(dir, "card_${card.id.take(8)}.png")
    val bmp: android.graphics.Bitmap? = when {
        card.images.isNotEmpty() -> {
            val f = store.imageFile(card.id, card.images.first())
            BitmapFactory.decodeFile(f.path)
        }
        card.hasCode -> {
            val square = card.format in listOf("QR_CODE", "AZTEC", "DATA_MATRIX")
            Barcode.renderBitmap(card.value, card.format, 1200, if (square) 1200 else 600)
        }
        else -> null
    }
    if (bmp == null) {
        shareCardText(ctx, card); return
    }
    java.io.FileOutputStream(out).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", out)
    val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, "Share card image"))
}

private fun shareCardPdf(ctx: Context, store: Store, card: Card) {
    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
    val out = java.io.File(dir, "card_${card.id.take(8)}.pdf")
    val doc = android.graphics.pdf.PdfDocument()
    val pageInfo = android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, 1).create()
    val page = doc.startPage(pageInfo)
    val canvas = page.canvas
    val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK; textSize = 18f; isAntiAlias = true }
    var y = 50f
    fun line(s: String, size: Float = 16f, bold: Boolean = false) {
        paint.textSize = size
        paint.typeface = if (bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        canvas.drawText(s, 40f, y, paint)
        y += size + 10f
    }
    line(card.title.ifBlank { "Card" }, 24f, true)
    if (card.org.isNotBlank()) line(card.org, 14f, false)
    line("Type: ${card.type}", 14f, false)
    if (card.value.isNotBlank()) line("Code (${card.formatLabel}): ${card.value}", 14f, false)
    if (card.expiry.isNotBlank()) line("Expiry: ${card.expiry}", 14f, false)
    if (card.notes.isNotBlank()) line("Notes: ${card.notes}", 13f, false)
    y += 10f
    val codeBmp: android.graphics.Bitmap? = if (card.hasCode) {
        val square = card.format in listOf("QR_CODE", "AZTEC", "DATA_MATRIX")
        Barcode.renderBitmap(card.value, card.format, 900, if (square) 900 else 450)
    } else null
    if (codeBmp != null) {
        val maxW = 515f; val ratio = maxW / codeBmp.width.toFloat()
        val h = (codeBmp.height * ratio).coerceAtMost(260f)
        val w = (h / codeBmp.height.toFloat()) * codeBmp.width.toFloat()
        canvas.drawBitmap(codeBmp, null as android.graphics.Rect?, android.graphics.RectF(40f, y, 40f + w, y + h), null)
        y += h + 16f
    }
    card.images.take(2).forEach { name ->
        val f = store.imageFile(card.id, name)
        val bmp = runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull() ?: return@forEach
        val maxW = 515f; val maxH = 260f
        val scale = minOf(maxW / bmp.width.toFloat(), maxH / bmp.height.toFloat(), 1f)
        val w = bmp.width * scale; val h = bmp.height * scale
        if (y + h > 800f) return@forEach
        canvas.drawBitmap(bmp, null as android.graphics.Rect?, android.graphics.RectF(40f, y, 40f + w, y + h), null)
        y += h + 12f
    }
    doc.finishPage(page)
    java.io.FileOutputStream(out).use { doc.writeTo(it) }
    doc.close()
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", out)
    val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, "Share card PDF"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpiryPickerDialog(initial: String, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = parseExpiryMillis(initial) ?: System.currentTimeMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(it) } }) { Text("OK", color = Stream.Lime) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = Stream.Muted) } }
    ) { DatePicker(state = state) }
}

private fun formatExpiryMillis(ms: Long): String {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)
}

private fun parseExpiryMillis(raw: String): Long? {
    val s = raw.trim()
    if (s.isBlank()) return null
    if (s.matches(Regex("\\d{4}"))) {
        val y = s.toIntOrNull() ?: return null
        return java.util.Calendar.getInstance().apply { clear(); set(java.util.Calendar.YEAR, y); set(java.util.Calendar.MONTH, java.util.Calendar.DECEMBER); set(java.util.Calendar.DAY_OF_MONTH, 31) }.timeInMillis
    }
    val formats = listOf("yyyy-MM-dd","dd/MM/yyyy","MM/dd/yyyy","dd.MM.yyyy","MM/yyyy","MM/yy","MMM yyyy","dd MMM yyyy","yyyy/MM/dd","yyyy-MM","MM-yyyy")
    for (f in formats) {
        val d = runCatching { java.text.SimpleDateFormat(f, java.util.Locale.US).apply { isLenient = false }.parse(s) }.getOrNull() ?: continue
        val cal = java.util.Calendar.getInstance().apply { time = d }
        val year = cal.get(java.util.Calendar.YEAR)
        if (year !in 1990..2100) continue
        return cal.timeInMillis
    }
    return null
}
