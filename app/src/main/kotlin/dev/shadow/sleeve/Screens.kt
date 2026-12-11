package dev.shadow.sleeve

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.runtime.*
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
                                val img = c.images.firstOrNull()?.let { store.imageFile(c.id, it) }
                                Box(Modifier.fillMaxWidth().padding(top = peek * idx)) {
                                    PassCard(c, Modifier.fillMaxWidth(), imageFile = img) { onOpen(c) }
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
                                val img = c.images.firstOrNull()?.let { store.imageFile(c.id, it) }
                                PassCard(c, Modifier.weight(1f), imageFile = img) { onOpen(c) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                "list" -> {
                    itemsIndexed(list, key = { _, c -> c.id }) { _, c ->
                        val img = c.images.firstOrNull()?.let { store.imageFile(c.id, it) }
                        CardRow(c, img) { onOpen(c) }
                    }
                }
                else -> {
                    itemsIndexed(list, key = { _, c -> c.id }) { _, c ->
                        val img = c.images.firstOrNull()?.let { store.imageFile(c.id, it) }
                        PassCard(c, Modifier.fillMaxWidth(), imageFile = img) { onOpen(c) }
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
}

@Composable
fun DetailScreen(card: Card, store: Store, onBack: () -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current; val view = LocalView.current
    var big by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    var photoVer by remember { mutableIntStateOf(0) }
    // Max brightness + keep-awake while a code is on screen.
    DisposableEffect(Unit) {
        val win = (ctx as Activity).window
        val old = win.attributes.screenBrightness
        win.attributes = win.attributes.also { it.screenBrightness = 1f }
        view.keepScreenOn = true
        onDispose { win.attributes = win.attributes.also { it.screenBrightness = old }; view.keepScreenOn = false }
    }
    BackHandler(big) { big = false }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 40.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            RoundBtn("‹", "Back", onClick = onBack)
            RoundBtn(if (card.favourite) "♥" else "♡", "Toggle favourite", if (card.favourite) Stream.Lime else Stream.Text) { store.toggleFav(card) }
        }
        Spacer(Modifier.height(20.dp))
        val front = card.images.firstOrNull()?.let { store.imageFile(card.id, it) }
        PassCard(card, Modifier.fillMaxWidth(), foot = false, imageFile = front)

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
            }
        }

        if (card.hasCode) {
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Code", style = T.titleMedium)
                    Text(card.formatLabel, style = T.bodySmall)
                }
                Box(Modifier.clip(RoundedCornerShape(18.dp)).clickable { big = true }) { CodeFoot(card) }
                Text(card.value, style = T.bodyMedium)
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
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Edit", onClick = onEdit)
            if (card.hasCode) Pill("Copy number", false) {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", card.value))
            }
            Pill("Duplicate", false) { store.duplicate(card); onBack() }
            Pill("Move up", false) { store.move(card.id, -1) }
            Pill("Move down", false) { store.move(card.id, 1) }
            Pill("Delete", false) { confirm = true }
        }
    }
    val photoName = viewPhoto
    if (photoName != null) {
        val f = store.imageFile(card.id, photoName)
        PhotoViewer(
            file = f,
            canEdit = true,
            onClose = { viewPhoto = null },
            onSave = { bmp -> store.replaceImage(card.id, photoName, bmp); photoVer++; viewPhoto = null }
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
    var scanning by remember { mutableStateOf(false) }
    val err = Barcode.validate(c.value, c.format)
    val canSave = c.title.isNotBlank() && err.isEmpty()
    val ctx = LocalContext.current
    var scanMsg by remember { mutableStateOf("") }
    var imgMsg by remember { mutableStateOf("") }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    var photoVer by remember { mutableIntStateOf(0) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val hit = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()?.let { bmp -> Barcode.decode(bmp) }
            if (hit != null) { c = c.copy(value = hit.value, format = hit.format); scanMsg = "Code detected (${hit.format.replace('_',' ')})" }
            else scanMsg = "No QR or barcode found in that photo."
        }
    }
    val addPhotos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val added = uris.mapNotNull { uri -> store.addImageFromUri(c.id, uri) }
        if (added.isNotEmpty()) { c = c.copy(images = c.images + added); imgMsg = "Added ${added.size} photo(s)." }
    }
    val addPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val added = store.importPdf(c.id, uri)
            if (added.isNotEmpty()) { c = c.copy(images = c.images + added); imgMsg = "Imported ${added.size} page(s) from PDF." }
            else imgMsg = "Couldn't read that PDF."
        }
    }

    val photoName = viewPhoto
    if (photoName != null) {
        val f = store.imageFile(c.id, photoName)
        PhotoViewer(
            file = f,
            canEdit = true,
            onClose = { viewPhoto = null },
            onSave = { bmp -> store.replaceImage(c.id, photoName, bmp); photoVer++; viewPhoto = null }
        )
        return
    }

    if (scanning) {
        ScanScreen(
            onResult = { hit -> c = c.copy(value = hit.value, format = hit.format); scanMsg = "Code detected (${hit.format.replace('_',' ')})"; scanning = false },
            onClose = { scanning = false }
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
        Text("Code format", style = T.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Card.FORMATS.forEach { (k, l) -> Chip(l, c.format == k) { c = c.copy(format = k) } } }
        GlassField("Code value", c.value, { c = c.copy(value = it) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Scan camera", false) { scanning = true }
            Pill("From photo", false) { pickPhoto.launch(arrayOf("image/*")) }
        }
        Text("Scan a QR/barcode or pick a photo of the card (including ID cards) to autofill the code.", style = T.bodySmall)
        if (scanMsg.isNotEmpty()) Text(scanMsg, color = if (scanMsg.startsWith("Code detected")) Stream.Lime else Stream.Coral, style = T.bodySmall)
        if (err.isNotEmpty()) Text(err, color = Stream.Coral, style = T.bodySmall)
        if (store.folders.isNotEmpty()) {
            Text("Folder", style = T.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("None", c.folderId.isEmpty()) { c = c.copy(folderId = "") }
                store.folders.forEach { f -> Chip(f.name, c.folderId == f.id) { c = c.copy(folderId = f.id) } }
            }
        }
        GlassField("Expiry (optional)", c.expiry, { c = c.copy(expiry = it) })
        Text("Photos / documents", style = T.bodySmall)
        Text("For ID cards, passports, or cards without a QR/barcode, attach photos or a PDF.", style = T.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Add photos", false) { addPhotos.launch(arrayOf("image/*")) }
            Pill("Import PDF", false) { addPdf.launch(arrayOf("application/pdf")) }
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
                    }
                }
            }
        }
        if (imgMsg.isNotEmpty()) Text(imgMsg, color = Stream.Lime, style = T.bodySmall)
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
fun SettingsScreen(store: Store, onImported: (Card?) -> Unit) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) msg = runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(store.toJson().toString(2).toByteArray()) }; "Backup saved" }.getOrDefault("Couldn't save the backup")
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull()
            msg = when {
                bytes == null -> "Couldn't read that file"
                bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> {
                    val pk = store.importPkPass(bytes)
                    if (pk != null) { onImported(pk); "Pass imported" }
                    else {
                        val n = store.importOssBackup(bytes)
                        if (n > 0) "Imported $n card(s) from OSS Card Wallet backup" else "That isn't a supported pass or backup"
                    }
                }
                store.importJson(bytes.decodeToString()) -> "Backup restored"
                else -> "That isn't a Sleeve backup"
            }
        }
    }
    val pickAutoBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            store.setBackupUri(uri)
            store.setAutoBackupEnabled(true)
            msg = if (store.backupNow()) "Auto backup enabled" else "Auto backup enabled, but first backup failed"
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 22.dp).padding(bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(16.dp))
        Text("Settings", style = T.displaySmall)
        Text("Everything stays on this device. No account, no network.", style = T.bodySmall)

        Section("Appearance") {
            SettingRow("True black", "Use a pure black background for AMOLED screens.") {
                Switch(store.trueBlack, { store.setTrueBlackEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
            }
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
        }

        Section("Security") {
            SettingRow("Hide app previews", "Block screenshots and hide the recents thumbnail.") {
                Switch(store.hidePreviews, { store.setHidePreviewsEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
            }
        }

        Section("Backup") {
            SettingRow("Auto backup", "Automatically write a JSON backup after changes.") {
                Switch(store.autoBackup, { on ->
                    if (on && store.backupUri.isBlank()) pickAutoBackup.launch("sleeve-backup.json") else store.setAutoBackupEnabled(on)
                }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Backup file", style = T.titleMedium)
                Text(if (store.backupUri.isBlank()) "No backup file selected." else store.backupUri.substringAfterLast('/').substringAfterLast("%2F").ifBlank { "Backup file selected" }, style = T.bodySmall)
                Text("Last backup: ${store.lastBackupText()}", style = T.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Choose file", false) { pickAutoBackup.launch("sleeve-backup.json") }
                Pill("Back up now", false) { msg = if (store.backupNow()) "Backup saved" else "Choose a backup file first" }
            }
            Text("Manual backup", style = T.titleMedium)
            Text("Export to JSON, restore it later, or import an Apple Wallet .pkpass / OSS Card Wallet backup.", style = T.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Export") { export.launch("sleeve-backup.json") }
                Pill("Import", false) { import.launch(arrayOf("*/*")) }
            }
            if (msg.isNotEmpty()) Text(msg, color = Stream.Lime, style = T.bodyMedium)
        }

        Section("About") {
            Text("Sleeve", style = T.titleLarge)
            Text("Version 0.1.6", style = T.bodyMedium)
            Text("A modern card wallet for passes, loyalty cards, tickets and IDs. Your data stays on this device.", style = T.bodySmall)
            Text("Derived from OSS-DocumentScanner Card Wallet (MIT) by Martin Guillon / Akylas. Sleeve rework by HikaruIchijyo.", style = T.bodySmall)
        }
    }
}
