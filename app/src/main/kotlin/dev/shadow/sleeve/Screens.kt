package dev.shadow.sleeve

import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    var selecting by remember { mutableStateOf(false) }
    var showTrash by remember { mutableStateOf(false) }
    var showMoveTo by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    val ctx = LocalContext.current
    val listScope = rememberCoroutineScope()

    fun closeSelection() { selecting = false; selected.clear() }
    fun toggle(id: String) { if (id in selected) selected.remove(id) else selected.add(id) }

    val all = store.sortedCards()
    val list = all.filter { c ->
        val basic = when {
            filter == "all" -> true
            filter == "fav" -> c.favourite
            filter.startsWith("folder:") -> c.folderId == filter.removePrefix("folder:")
            filter == "expiring" -> c.isExpiringSoon || c.isExpired
            filter == "photos" -> c.images.isNotEmpty()
            filter == "balance" -> c.hasBalance
            else -> true
        }
        basic && (q.isBlank() || c.matches(q))
    }
    val recents = store.recentCards(10)
    val expiringSoon = all.filter { it.isExpiringSoon || it.isExpired }.sortedBy { it.expiryDays ?: Int.MAX_VALUE }
    val lowBalance = all.filter { it.hasBalance && it.balance <= store.lowBalanceThreshold }
    val showHomeExtras = filter == "all" && q.isBlank() && !selecting

    val exportSelected = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null && selected.isNotEmpty()) {
            val ids = selected.toSet()
            val bytes = store.exportBytesFor(ids)
            listScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
            }
            closeSelection()
        }
    }

    val selectedCards = all.filter { it.id in selected }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp)) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(if (selecting) "${selected.size} selected" else "Sleeve", style = T.bodySmall)
                    Text(if (selecting) "Choose an action" else "Your passes", style = T.displaySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selecting) {
                        RoundBtn("✕", "Cancel selection") { closeSelection() }
                        RoundBtn("✓", "Select all") {
                            if (selected.size == list.size) selected.clear() else { selected.clear(); selected.addAll(list.map { it.id }) }
                        }
                    } else {
                        listOf("stack" to "▥", "cards" to "▢", "grid" to "▦", "list" to "≡").forEach { (k, g) ->
                            val on = store.viewStyle == k
                            val desc = when (k) { "stack" -> "Stack view"; "cards" -> "Card view"; "grid" -> "Grid view"; else -> "List view" }
                            Box(Modifier.size(38.dp).clip(CircleShape).then(if (on) Modifier.background(Stream.Lime) else Modifier.glass(CircleShape)).clickable { store.setViewStylePref(k) }.semantics { contentDescription = desc }, Alignment.Center) {
                                Text(g, color = if (on) Stream.OnLime else Stream.Muted, style = T.labelLarge)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            BasicTextField(
                q, { q = it }, singleLine = true, textStyle = T.bodyLarge, cursorBrush = SolidColor(Stream.Lime),
                modifier = Modifier.fillMaxWidth().glass(CircleShape).padding(horizontal = 20.dp, vertical = 14.dp).semantics { contentDescription = "Search passes" },
                decorationBox = { inner -> Box { if (q.isEmpty()) Text("Search names, notes, code values", style = T.bodySmall); inner() } },
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("All", filter == "all") { filter = "all" }
                Chip("Favourites", filter == "fav") { filter = "fav" }
                Chip("Expiring", filter == "expiring") { filter = "expiring" }
                if (store.trashedCount > 0) Chip("Trash (${store.trashedCount})", false) { showTrash = true }
                store.folders.forEach { f -> Chip(f.name, filter == "folder:${f.id}") { filter = "folder:${f.id}" } }
                Chip("Photos", filter == "photos") { filter = "photos" }
                Chip("Balance", filter == "balance") { filter = "balance" }
                Chip("Folder", false) { newFolder = true }
            }
            Spacer(Modifier.height(16.dp))
            if (list.isEmpty() && !showHomeExtras) {
                Box(Modifier.fillMaxSize().padding(bottom = 120.dp), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (store.cards.isEmpty()) "No passes yet" else "Nothing matches", style = T.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (store.cards.isEmpty()) "Tap + to add your first card, or share a photo or PDF to Sleeve."
                            else "Try another search or filter.",
                            style = T.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            } else LazyColumn(contentPadding = PaddingValues(bottom = if (selecting) 190.dp else 130.dp), verticalArrangement = Arrangement.spacedBy(if (store.viewStyle == "grid") 10.dp else 12.dp)) {
                if (store.cards.isEmpty() && showHomeExtras) {
                    item(key = "first-run") {
                        Column(Modifier.fillMaxWidth().glass().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Welcome to Sleeve", style = T.titleLarge)
                            Text("Add a loyalty card, ticket or pass with +. You can also share a photo or PDF from another app straight into Sleeve.", style = T.bodySmall)
                        }
                    }
                }
                if (showHomeExtras && recents.isNotEmpty() && store.sortBy != "recent") {
                    item(key = "recent-title") { HomeSectionTitle("Recently used") }
                    item(key = "recent-row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(recents, key = { it.id }) { c ->
                                Box(Modifier.width(236.dp)) {
                                    CardRow(c, store.frontImageFile(c), onLongClick = { selecting = true; toggle(c.id) }) {
                                        store.touchUsed(c.id); onOpen(c)
                                    }
                                }
                            }
                        }
                    }
                }
                if (showHomeExtras && expiringSoon.isNotEmpty()) {
                    item(key = "expiring-title") { HomeSectionTitle("Expiring soon") }
                    item(key = "expiring-row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(expiringSoon, key = { "exp-" + it.id }) { c ->
                                Box(Modifier.width(206.dp)) {
                                    PassCard(c, Modifier.fillMaxWidth(), imageFile = store.frontImageFile(c), onLongClick = { selecting = true; toggle(c.id) }) {
                                        store.touchUsed(c.id); onOpen(c)
                                    }
                                }
                            }
                        }
                    }
                }
                if (showHomeExtras && lowBalance.isNotEmpty()) {
                    item(key = "balance-title") { HomeSectionTitle("Low balance") }
                    item(key = "balance-row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(lowBalance, key = { "bal-" + it.id }) { c ->
                                Box(Modifier.width(206.dp)) {
                                    PassCard(c, Modifier.fillMaxWidth(), imageFile = store.frontImageFile(c), onLongClick = { selecting = true; toggle(c.id) }) {
                                        store.touchUsed(c.id); onOpen(c)
                                    }
                                }
                            }
                        }
                    }
                }
                if (showHomeExtras && recents.isNotEmpty()) item(key = "all-title") { HomeSectionTitle("All passes") }
                when (store.viewStyle) {
                    "stack" -> {
                        item(key = "stack") {
                            val peek = 84.dp
                            val cardH = 220.dp
                            val totalH = cardH + peek * (list.size - 1).coerceAtLeast(0)
                            Box(Modifier.fillMaxWidth().height(totalH)) {
                                list.forEachIndexed { idx, c ->
                                    val reveal = remember(c.id, store.reducedMotion) { Animatable(if (store.reducedMotion) 1f else 0f) }
                                    LaunchedEffect(c.id, store.reducedMotion) {
                                        if (store.reducedMotion) reveal.snapTo(1f)
                                        else reveal.animateTo(1f, tween(durationMillis = 320, delayMillis = idx * 55))
                                    }
                                    Box(Modifier.fillMaxWidth().padding(top = peek * idx).graphicsLayer {
                                        alpha = reveal.value
                                        translationY = (1f - reveal.value) * 46f
                                    }) {
                                        SelectablePass(c, store, selecting, c.id in selected, Modifier.fillMaxWidth(),
                                            onOpen = { store.touchUsed(c.id); onOpen(c) },
                                            onLong = { selecting = true; toggle(c.id) },
                                            onSelect = { toggle(c.id) })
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
                                    SelectablePass(c, store, selecting, c.id in selected, Modifier.weight(1f),
                                        onOpen = { store.touchUsed(c.id); onOpen(c) },
                                        onLong = { selecting = true; toggle(c.id) },
                                        onSelect = { toggle(c.id) })
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    "list" -> {
                        itemsIndexed(list, key = { _, c -> c.id }) { _, c ->
                            Box {
                                CardRow(c, store.frontImageFile(c), onLongClick = { if (selecting) toggle(c.id) else { selecting = true; toggle(c.id) } }) {
                                    if (selecting) toggle(c.id) else { store.touchUsed(c.id); onOpen(c) }
                                }
                                if (selecting) SelectionBadge(c.id in selected, Modifier.align(Alignment.TopStart).padding(8.dp))
                            }
                        }
                    }
                    else -> {
                        itemsIndexed(list, key = { _, c -> c.id }) { _, c ->
                            SelectablePass(c, store, selecting, c.id in selected, Modifier.fillMaxWidth(),
                                onOpen = { store.touchUsed(c.id); onOpen(c) },
                                onLong = { selecting = true; toggle(c.id) },
                                onSelect = { toggle(c.id) })
                        }
                    }
                }
            }
        }

        if (selecting) {
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(24.dp)).background(Color(0xF2181B21)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(24.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Favourite", false, Modifier.weight(1f)) {
                        val makeFav = selectedCards.any { !it.favourite }
                        selectedCards.forEach { if (it.favourite != makeFav) store.toggleFav(it) }
                    }
                    Pill("Move", false, Modifier.weight(1f)) { showMoveTo = true }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Export", false, Modifier.weight(1f)) { exportSelected.launch("sleeve-selected.zip") }
                    Pill("Trash", false, Modifier.weight(1f)) {
                        selected.toList().forEach { store.trash(it) }
                        closeSelection()
                    }
                }
            }
        }

        val undoCard = store.lastTrashed
        LaunchedEffect(undoCard?.id) {
            if (undoCard != null) {
                kotlinx.coroutines.delay(6000)
                if (store.lastTrashed?.id == undoCard.id) store.dismissUndo()
            }
        }
        if (undoCard != null && !selecting) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp, start = 16.dp, end = 16.dp)
                    .clip(CircleShape).background(Color(0xF220242B)).border(1.dp, Color(0x33FFFFFF), CircleShape)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Moved “${undoCard.title.take(22)}” to Trash", style = T.bodySmall, modifier = Modifier.weight(1f))
                Text("Undo", color = Stream.Lime, style = T.labelLarge, modifier = Modifier.clickable { store.undoTrash() }.padding(start = 12.dp))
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

    if (showMoveTo) {
        AlertDialog(
            onDismissRequest = { showMoveTo = false }, containerColor = Color(0xFF1B1E24),
            title = { Text("Move to folder", style = T.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${selected.size} card(s) will move.", style = T.bodySmall)
                    if (store.folders.isEmpty()) Text("No folders yet. Create one from the home chips first.", style = T.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("None", false) {
                            selectedCards.forEach { store.upsert(it.copy(folderId = "")) }
                            closeSelection(); showMoveTo = false
                        }
                        store.folders.forEach { f ->
                            Chip(f.name, false) {
                                selectedCards.forEach { store.upsert(it.copy(folderId = f.id)) }
                                closeSelection(); showMoveTo = false
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ showMoveTo = false }) { Text("Cancel", color = Stream.Muted) } },
        )
    }

    if (showTrash) {
        AlertDialog(
            onDismissRequest = { showTrash = false }, containerColor = Color(0xFF1B1E24),
            title = { Text("Trash", style = T.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val trashed = store.trashedCards()
                    if (trashed.isEmpty()) Text("Trash is empty.", style = T.bodySmall)
                    trashed.take(8).forEach { c ->
                        Row(Modifier.fillMaxWidth().glass().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(c.title.ifBlank { "Card" }, style = T.bodyMedium, modifier = Modifier.weight(1f))
                            Text("Restore", color = Stream.Lime, style = T.bodySmall, modifier = Modifier.clickable { store.restore(c.id) }.padding(start = 10.dp))
                        }
                    }
                    if (trashed.size > 8) Text("+${trashed.size - 8} more", style = T.bodySmall)
                }
            },
            confirmButton = {
                if (store.trashedCount > 0) TextButton({ store.emptyTrash(); showTrash = false }) { Text("Empty Trash", color = Stream.Coral) }
            },
            dismissButton = { TextButton({ showTrash = false }) { Text("Close", color = Stream.Muted) } },
        )
    }
}

@Composable
private fun HomeSectionTitle(text: String) {
    Text(text, style = T.titleMedium, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
}

@Composable
private fun SelectablePass(
    card: Card, store: Store, selecting: Boolean, selected: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit, onLong: () -> Unit, onSelect: () -> Unit,
) {
    Box(modifier.then(if (selecting) Modifier.semantics { stateDescription = if (selected) "Selected" else "Not selected" } else Modifier)) {
        PassCard(
            card, Modifier.fillMaxWidth(), imageFile = store.frontImageFile(card),
            onLongClick = { if (selecting) onSelect() else onLong() },
            onClick = { if (selecting) onSelect() else onOpen() },
        )
        if (selecting) SelectionBadge(selected, Modifier.align(Alignment.TopEnd).padding(12.dp))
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
@OptIn(ExperimentalMaterial3Api::class)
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
    var showBalance by remember { mutableStateOf(false) }
    var showPinAsk by remember { mutableStateOf(false) }
    var pendingUnlock by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pinTry by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf("") }
    var revealed by remember(card.id) { mutableStateOf(false) }
    var bodyUnlocked by remember(card.id) { mutableStateOf(!card.locked) }
    var showShare by remember { mutableStateOf(false) }
    var sharePdfDetails by remember { mutableStateOf(false) }
    val codeHidden = card.locked && store.hasPin() && !bodyUnlocked

    fun askPinThen(action: () -> Unit) {
        if (!store.hasPin()) { action(); return }
        pinTry = ""; pinErr = ""; pendingUnlock = action; showPinAsk = true
    }

    val credentialLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) { pendingUnlock?.invoke() } else { actionMsg = "Card stays locked" }
        pendingUnlock = null
    }
    /** Runs [action] once the per-card lock is satisfied. Falls back to PIN, then device lock. */
    fun withUnlock(action: () -> Unit) {
        if (!card.locked) { bodyUnlocked = true; action(); return }
        if (store.hasPin()) { askPinThen { bodyUnlocked = true; action() }; return }
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val intent = runCatching { km.createConfirmDeviceCredentialIntent("Unlock card", "Confirm it's you to view this card") }.getOrNull()
        if (intent != null) {
            pendingUnlock = { bodyUnlocked = true; action() }
            runCatching { credentialLauncher.launch(intent) }.onFailure { bodyUnlocked = true; action() }
        } else {
            bodyUnlocked = true; actionMsg = "No PIN or device lock set — add one in Settings › Security."
        }
    }

    LaunchedEffect(card.id) { store.touchUsed(card.id) }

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
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconRoundBtn(Icons.Outlined.Share, "Share card") { withUnlock { showShare = true } }
                RoundBtn(if (card.favourite) "♥" else "♡", "Toggle favourite", if (card.favourite) Stream.Lime else Stream.Text) { store.toggleFav(card) }
            }
        }
        Spacer(Modifier.height(20.dp))
        PassCard(card, Modifier.fillMaxWidth(), foot = false, imageFile = store.frontImageFile(card))

        val bodyVisible = !card.locked || bodyUnlocked
        if (card.locked && !bodyUnlocked) {
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("🔒 Locked card", style = T.titleMedium)
                Text("Details, code and secret fields stay hidden until you unlock.", style = T.bodySmall)
                Pill("Unlock", true) { withUnlock { } }
            }
        }

        if (bodyVisible) {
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
            if (card.hasBalance) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Balance", style = T.bodySmall); Text(card.balanceText(), style = T.bodyMedium, color = if (card.balance <= store.lowBalanceThreshold) Stream.Coral else Stream.Text) }
            if (card.hasCode) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Number", style = T.bodySmall); Text(card.displayValue, style = T.bodyMedium) }
            card.fields.forEach { f ->
                val masked = f.secret && !revealed
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(f.label, style = T.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (masked) "••••••" else f.value, style = T.bodyMedium)
                        if (f.secret) Text(if (masked) "Show" else "Hide", style = T.bodySmall, color = Stream.Lime, modifier = Modifier.clickable { if (!revealed) withUnlock { revealed = true } else revealed = false })
                    }
                }
            }
            if (card.notes.isNotBlank()) Text(card.notes, style = T.bodyMedium)
            if (card.fields.any { it.secret } && !revealed) Text("Secret fields are masked.", style = T.bodySmall, color = Stream.Muted)
        }

        if (card.hasCode) {
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Code view", style = T.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Rotation", style = T.bodySmall); Text("${card.codeRotate}°", style = T.bodySmall, color = Stream.Lime)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 90, 180, 270).forEach { r -> Chip("$r°", card.codeRotate == r) { store.setCodeView(card.id, rotate = r) } }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Size", style = T.bodySmall); Text("${(card.codeScale * 100).toInt()}%", style = T.bodySmall, color = Stream.Lime)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Smaller", false) { store.setCodeView(card.id, scale = (card.codeScale - 0.1f)) }
                    Chip("Reset", card.codeScale == 1f) { store.setCodeView(card.id, scale = 1f) }
                    Chip("Bigger", false) { store.setCodeView(card.id, scale = (card.codeScale + 0.1f)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Invert colours", style = T.bodySmall)
                    Switch(checked = card.codeInvert, onCheckedChange = { store.setCodeView(card.id, invert = it) })
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Edit", onClick = onEdit)
            if (card.hasCode) Pill("Copy number", false) {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", card.displayValue))
                store.touchUsed(card.id); actionMsg = "Number copied"
            }
            Pill(if (card.locked) "Unlock card" else "Lock card", card.locked) {
                if (card.locked) withUnlock { } else {
                    if (!store.hasPin()) actionMsg = "Tip: set a PIN in Settings › Security."
                    store.setCardLocked(card.id, true); bodyUnlocked = false; actionMsg = "Card locked"
                }
            }
            Pill("Add to Home", false) { actionMsg = pinShortcut(ctx, card) }
            Pill(if (card.hasBalance) "Edit balance" else "Add balance", false) { showBalance = true }
            if (card.images.isNotEmpty()) Pill("Match photo colour", false) {
                val s = store.autoStyleFromPhoto(card.id)
                if (s != null) { store.upsert(card.copy(style = s)); actionMsg = "Accent matched to photo" } else actionMsg = "Could not read a colour from the photo"
            }
            if (card.images.isNotEmpty()) Pill(if (scanBusy) "Detecting..." else "Re-detect code", false) { runDetect(force = true) }
            Pill("Duplicate", false) { store.duplicate(card); onBack() }
            Pill("Move up", false) { actionMsg = if (store.move(card.id, -1)) "Moved up" else "Already at top" }
            Pill("Move down", false) { actionMsg = if (store.move(card.id, 1)) "Moved down" else "Already at bottom" }
            Pill("Trash", false) { confirm = true }
        }
        if (actionMsg.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(actionMsg, style = T.bodySmall, color = Stream.Lime) }
        if (showShare) {
            ModalBottomSheet(
                onDismissRequest = { showShare = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color(0xFF14161B),
                contentColor = Stream.Text,
                dragHandle = {
                    Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0x66FFFFFF)))
                }
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 8.dp, bottom = 38.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Share card", style = T.titleLarge)
                        Text("Share this card as text, images, or PDF.", style = T.bodySmall)
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF202329)).border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Include details in PDF", style = T.titleMedium)
                            Text("Name, QR and fields. Off = photos only.", style = T.bodySmall)
                        }
                        Switch(
                            sharePdfDetails,
                            { sharePdfDetails = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(Color(0xFF202329)).clickable { showShare = false; shareCardText(ctx, card) }.padding(horizontal = 8.dp), Alignment.Center) {
                            Text("Text", style = T.labelLarge, color = Stream.Text)
                        }
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(Color(0xFF202329)).clickable { showShare = false; shareCardImage(ctx, store, card) }.padding(horizontal = 8.dp), Alignment.Center) {
                            Text("Images", style = T.labelLarge, color = Stream.Text)
                        }
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(Color(0xFF202329)).clickable { showShare = false; shareCardPdf(ctx, store, card, sharePdfDetails) }.padding(horizontal = 8.dp), Alignment.Center) {
                            Text("PDF", style = T.labelLarge, color = Stream.Text)
                        }
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(Color(0xFF202329)).clickable { showShare = false }.padding(horizontal = 8.dp), Alignment.Center) {
                            Text("Cancel", style = T.labelLarge, color = Stream.Muted)
                        }
                    }
                }
            }
        }
        }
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
        title = { Text("Move ${card.title} to Trash?", style = T.titleLarge) }, text = { Text("You can restore it later from Trash.", style = T.bodyMedium) },
        confirmButton = { TextButton({ store.trash(card.id); confirm = false; onBack() }) { Text("Trash", color = Stream.Coral) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Keep", color = Stream.Muted) } },
    )

    if (showBalance) {
        var amount by remember { mutableStateOf(if (card.hasBalance) card.balance.toString() else "") }
        var currency by remember { mutableStateOf(card.currency.ifBlank { "€" }) }
        AlertDialog(
            onDismissRequest = { showBalance = false }, containerColor = Color(0xFF1B1E24),
            title = { Text("Balance", style = T.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassField("Amount", amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' } }, keyboard = KeyboardType.Decimal)
                    GlassField("Currency", currency, { currency = it.take(4) })
                    Text("Leave the amount empty to turn balance tracking off.", style = T.bodySmall)
                }
            },
            confirmButton = {
                TextButton({
                    val v = amount.trim().toDoubleOrNull()
                    store.setCardBalance(card.id, v, currency.ifBlank { "€" })
                    showBalance = false; actionMsg = if (v == null) "Balance removed" else "Balance saved"
                }) { Text("Save", color = Stream.Lime) }
            },
            dismissButton = { TextButton({ showBalance = false }) { Text("Cancel", color = Stream.Muted) } },
        )
    }

    if (showPinAsk) AlertDialog(
        onDismissRequest = { showPinAsk = false; pendingUnlock = null }, containerColor = Color(0xFF1B1E24),
        title = { Text("Enter PIN", style = T.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField("PIN", pinTry, { pinTry = it.filter { ch -> ch.isDigit() }.take(12) }, keyboard = KeyboardType.NumberPassword)
                if (pinErr.isNotBlank()) Text(pinErr, style = T.bodySmall, color = Stream.Coral)
            }
        },
        confirmButton = { TextButton({
            if (store.verifyPin(pinTry)) { showPinAsk = false; pinErr = ""; pendingUnlock?.invoke(); pendingUnlock = null }
            else { pinErr = "Wrong PIN, try again."; pinTry = "" }
        }) { Text("Unlock", color = Stream.Lime) } },
        dismissButton = { TextButton({ showPinAsk = false; pendingUnlock = null }) { Text("Cancel", color = Stream.Muted) } },
    )
}

@Composable
fun EditorScreen(initial: Card?, store: Store, initialImage: Uri? = null, onClose: () -> Unit) {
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

    var seedHandled by remember { mutableStateOf(false) }
    LaunchedEffect(initialImage) {
        if (initialImage != null && !seedHandled) {
            seedHandled = true
            val mime = ctx.contentResolver.getType(initialImage) ?: ""
            val added = if (mime == "application/pdf") store.importPdf(c.id, initialImage)
                else listOfNotNull(store.addImageFromUri(c.id, initialImage))
            if (added.isNotEmpty()) {
                c = c.copy(images = c.images + added)
                val found = added.flatMap { store.decodeImageCodes(c.id, it) }.distinctBy { it.format + "|" + it.value }
                if (found.isEmpty()) imgMsg = "Shared ${if (mime == "application/pdf") "PDF" else "photo"} added. No code detected (crop or enter manually)."
                else applyFound(found, "shared file")
            } else imgMsg = "Couldn't read the shared file."
        }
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
        if (initial == null) {
            Text("Start from a template (optional)", style = T.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Templates.ALL.forEach { tpl ->
                    val active = c.fields.any { f -> tpl.fields.any { it.label == f.label } }
                    Chip(tpl.name, active) { c = Templates.apply(c, tpl) }
                }
            }
        }
        val dupes = remember(c.title, c.org, c.value, c.format, c.id, store.cards) {
            if (c.title.isNotBlank() || c.value.isNotBlank()) store.similarCards(c, excludeId = c.id) else emptyList()
        }
        if (dupes.isNotEmpty()) {
            Text("Possible duplicate of “${dupes.first().title.ifBlank { "another card" }}”.", color = Color(0xFFFFB74D), style = T.bodySmall)
        }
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

        // Custom fields
        Text("Fields", style = T.bodySmall)
        c.fields.forEachIndexed { idx, f ->
            Column(Modifier.fillMaxWidth().glass().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField("Label", f.label, { v -> c = c.copy(fields = c.fields.mapIndexed { i, x -> if (i == idx) x.copy(label = v) else x }) })
                GlassField("Value", f.value, { v -> c = c.copy(fields = c.fields.mapIndexed { i, x -> if (i == idx) x.copy(value = v) else x }) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chip(if (f.secret) "Secret" else "Visible", f.secret) { c = c.copy(fields = c.fields.mapIndexed { i, x -> if (i == idx) x.copy(secret = !x.secret) else x }) }
                    Text("Remove", color = Stream.Coral, style = T.bodySmall, modifier = Modifier.clickable { c = c.copy(fields = c.fields.filterIndexed { i, _ -> i != idx }) }.padding(start = 6.dp))
                }
            }
        }
        Pill("Add field", false) { c = c.copy(fields = c.fields + Field("", "")) }

        // Balance tracking (optional)
        GlassField(
            "Balance (optional)",
            if (c.balanceEnabled) c.balance.toString() else "",
            { v ->
                val clean = v.filter { ch -> ch.isDigit() || ch == '.' }
                val num = clean.toDoubleOrNull()
                c = c.copy(balance = num ?: c.balance, balanceEnabled = clean.isNotBlank(), currency = c.currency.ifBlank { "€" })
            },
            keyboard = KeyboardType.Decimal,
        )
        if (c.balanceEnabled) GlassField("Currency", c.currency, { c = c.copy(currency = it.take(4)) })

        Row(Modifier.fillMaxWidth().glass().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Lock this card", style = T.titleMedium)
                Text("Requires PIN or device lock to show details.", style = T.bodySmall)
            }
            Switch(checked = c.locked, onCheckedChange = { c = c.copy(locked = it) })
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
        SettingsCategoryRow("Security", "App lock, per-card lock and secrets") { onOpen("security") }
        SettingsCategoryRow("Backup", "Backup health, restore points, export, storage") { onOpen("backup") }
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

/**
 * ACTION_CREATE_DOCUMENT with persistable access, so a chosen backup file keeps working after a
 * restart. The stock contract doesn't request the persistable flag, which made the grant vanish.
 */
private class CreatePersistableDocument(private val mime: String) : ActivityResultContract<String, Uri?>() {
    override fun createIntent(context: Context, input: String): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(mime)
            .putExtra(Intent.EXTRA_TITLE, input)
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/** ACTION_OPEN_DOCUMENT_TREE with persistable read/write access for a backup folder. */
private class PickPersistableFolder : ActivityResultContract<Unit?, Uri?>() {
    override fun createIntent(context: Context, input: Unit?): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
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
    var selectedExportIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingSelectedIds by remember { mutableStateOf<Set<String>?>(null) }
    var reDetectMsg by remember { mutableStateOf("") }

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
    val pickAutoBackupFile = rememberLauncherForActivityResult(CreatePersistableDocument("application/zip")) { uri ->
        if (uri != null) {
            val kept = store.adoptBackupTarget(uri, folder = false)
            msg = if (!kept) "Access to that file couldn't be kept. Choose a folder instead."
            else "Auto backup is on. First backup started."
        }
    }
    val pickAutoBackupFolder = rememberLauncherForActivityResult(PickPersistableFolder()) { uri ->
        if (uri != null) {
            val kept = store.adoptBackupTarget(uri, folder = true)
            msg = if (!kept) "Access to that folder couldn't be kept. Try another folder, or choose a file."
            else "Auto backup is on. First backup started."
        }
    }

    val exportSelected = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val ids = pendingSelectedIds
        pendingSelectedIds = null
        if (uri != null && ids != null) {
            msg = runCatching {
                ctx.contentResolver.openOutputStream(uri)!!.use { it.write(store.exportBytesFor(ids)) }
                "Exported ${ids.size} card(s)"
            }.getOrElse { "Couldn't save the export" }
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
                        listOf("manual" to "Manual", "newest" to "Newest", "name" to "Name", "favourites" to "Favourites", "recent" to "Recent").forEach { (k, label) ->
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
                Section("Motion") {
                    SettingRow("Reduce motion", "Turn off the card stack animation and gentler transitions.") {
                        Switch(store.reducedMotion, { store.setReducedMotionEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                }
            }
            "security" -> {
                var pinEdit by remember { mutableStateOf(false) }
                var pinNew by remember { mutableStateOf("") }
                var pinErr by remember { mutableStateOf("") }
                var pinGoal by remember { mutableStateOf("") }
                Section("Privacy") {
                    SettingRow("Hide app previews", "Block screenshots and hide the recents thumbnail.") {
                        Switch(store.hidePreviews, { store.setHidePreviewsEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                }
                Section("App lock") {
                    SettingRow("Lock Sleeve", "Ask for your PIN or device lock when opening the app.") {
                        Switch(store.lockEnabled, { on ->
                            store.setAppLockEnabled(on)
                            if (on && !store.hasPin()) { pinGoal = ""; pinNew = ""; pinErr = ""; pinEdit = true }
                        }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                    if (store.lockEnabled) {
                        Text("Unlock method", style = T.titleMedium)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip("Device lock", store.effectiveUnlockMethod() == "device") { store.setUnlockMethodPref("device") }
                            Chip("Sleeve PIN", store.effectiveUnlockMethod() == "pin") {
                                if (store.hasPin()) store.setUnlockMethodPref("pin") else { pinGoal = "pin"; pinNew = ""; pinErr = ""; pinEdit = true }
                            }
                            Chip("Both", store.effectiveUnlockMethod() == "both") {
                                if (store.hasPin()) store.setUnlockMethodPref("both") else { pinGoal = "both"; pinNew = ""; pinErr = ""; pinEdit = true }
                            }
                        }
                        Text("Device lock uses your fingerprint, face or Android screen lock. Sleeve never sees it.", style = T.bodySmall)
                        Text("Auto-lock after", style = T.titleMedium)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Immediately", 1 to "1 min", 5 to "5 min", 15 to "15 min", 30 to "30 min").forEach { (m, label) ->
                                Chip(label, store.autoLockMinutes == m) { store.setAutoLockTimeout(m) }
                            }
                        }
                        Text("Time away before Sleeve asks again.", style = T.bodySmall)
                    }
                    SettingRow(if (store.hasPin()) "Change PIN" else "Set a PIN", "A 4–12 digit PIN used by the app lock and locked cards.") {
                        Pill(if (store.hasPin()) "Change" else "Set", false) { pinGoal = ""; pinNew = ""; pinErr = ""; pinEdit = true }
                    }
                    if (store.hasPin()) Pill("Remove PIN", false) { store.setPin(""); store.setAppLockEnabled(false); msg = "PIN removed and app lock turned off" }
                }
                Section("Vault summary") {
                    Text("${store.lockedCardCount()} locked card(s)", style = T.bodyMedium)
                    Text("${store.secretCardCount()} card(s) with secrets · ${store.secretFieldCount()} secret field(s)", style = T.bodySmall)
                    Text("${store.secretFreeCardCount()} card(s) have no secrets or lock.", style = T.bodySmall, color = Stream.Muted)
                    if (!store.hasPin()) Text("Set a PIN to protect locked cards — without one, your device lock is used.", style = T.bodySmall, color = Color(0xFFFFB74D))
                }
                Section("Backup privacy") {
                    SettingRow("Include secrets in backups", "When off, secret fields and locked cards are left out of exported and auto backups.") {
                        Switch(store.includeSecretsInBackup, { store.setIncludeSecretsInBackupEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                    Text("Secrets always stay readable on this device.", style = T.bodySmall)
                }
                Section("Notes") {
                    Text("Sleeve stores cards only on this device. There are no accounts, no cloud sync, and no network access.", style = T.bodySmall)
                }
                if (pinEdit) AlertDialog(
                    onDismissRequest = { pinGoal = ""; pinEdit = false }, containerColor = Color(0xFF1B1E24),
                    title = { Text(if (store.hasPin()) "Change PIN" else "Set a PIN", style = T.titleLarge) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlassField("New PIN", pinNew, { pinNew = it.filter { ch -> ch.isDigit() }.take(12) }, keyboard = KeyboardType.NumberPassword)
                            if (pinErr.isNotBlank()) Text(pinErr, style = T.bodySmall, color = Stream.Coral)
                            Text("Use 4–12 digits. You'll need it to unlock Sleeve and locked cards.", style = T.bodySmall)
                        }
                    },
                    confirmButton = { TextButton({
                        if (pinNew.length >= 4) {
                            store.setPin(pinNew)
                            store.setAppLockEnabled(true)
                            if (pinGoal.isNotBlank()) store.setUnlockMethodPref(pinGoal)
                            pinGoal = ""
                            pinEdit = false; pinNew = ""; msg = "PIN saved"
                        } else pinErr = "Use at least 4 digits."
                    }) { Text("Save", color = Stream.Lime) } },
                    dismissButton = { TextButton({ pinGoal = ""; pinEdit = false }) { Text("Cancel", color = Stream.Muted) } },
                )
                if (msg.isNotEmpty()) Text(msg, color = Stream.Lime, style = T.bodyMedium)
            }
            "backup" -> {
                val health = store.backupHealth()
                val busy = store.backupBusy
                val statusTint = when {
                    !health.hasTarget -> Stream.Muted
                    health.ok -> Stream.Lime
                    else -> Color(0xFFFFB74D)
                }
                val loc = when {
                    store.backupFolderUri.isNotBlank() -> "Folder: " + store.backupFolderUri.substringAfterLast('/').substringAfterLast("%2F").substringAfterLast("%3A").ifBlank { "Selected folder" }
                    store.backupUri.isNotBlank() -> "File: " + store.backupUri.substringAfterLast('/').substringAfterLast("%2F").ifBlank { "Selected file" }
                    else -> "No backup location selected."
                }
                Section("Backup") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            when {
                                !health.hasTarget -> "No backup location yet"
                                store.lastBackupError.isNotBlank() -> "Backup needs attention"
                                else -> health.label
                            },
                            style = T.titleLarge,
                            color = statusTint,
                        )
                        Text("Last backup: ${store.lastBackupText()}", style = T.bodyMedium)
                        Text(loc, style = T.bodySmall, color = Stream.Muted)
                        Text(
                            if (store.backupEncrypted) "Backups are encrypted (AES-256-GCM)." else "Backups are not encrypted.",
                            style = T.bodySmall, color = Stream.Muted,
                        )
                    }
                    if (store.lastBackupError.isNotBlank()) {
                        Text(store.lastBackupError, style = T.bodySmall, color = Stream.Coral)
                    }
                    Pill(
                        text = when {
                            busy -> "Backing up…"
                            !health.hasTarget -> "Choose a backup folder"
                            health.permissionLost -> "Reconnect backup folder"
                            else -> "Back up now"
                        },
                        primary = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (busy) return@Pill
                        if (!health.hasTarget || health.permissionLost) pickAutoBackupFolder.launch(Unit)
                        else store.backupNowAsync()
                    }
                    if (health.hasTarget) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(if (store.backupFolderUri.isNotBlank()) "Change folder" else "Use a folder instead", false, Modifier.weight(1f)) {
                                pickAutoBackupFolder.launch(Unit)
                            }
                            Pill(if (store.backupUri.isNotBlank()) "Change file" else "Use a file instead", false, Modifier.weight(1f)) {
                                pickAutoBackupFile.launch(if (store.backupEncrypted) "sleeve-backup.sleeve" else "sleeve-backup.zip")
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(if (store.verifyBusy) "Verifying…" else "Verify last backup", false, Modifier.weight(1f)) {
                                if (!store.verifyBusy) store.verifyLatestBackupAsync()
                            }
                            Pill("Disconnect", false, Modifier.weight(1f)) {
                                store.disconnectBackupTarget()
                            }
                        }
                        if (store.verifyMessage.isNotBlank()) Text(
                            store.verifyMessage,
                            style = T.bodySmall,
                            color = if (store.verifyMessage.startsWith("Verified")) Stream.Lime else Color(0xFFFFB74D),
                        )
                    }
                    SettingRow("Automatic backup", "Saves quietly after every change and when you leave the app.") {
                        Switch(store.autoBackup, { on ->
                            if (on && !store.hasBackupTarget()) pickAutoBackupFolder.launch(Unit) else store.setAutoBackupEnabled(on)
                        }, colors = SwitchDefaults.colors(checkedTrackColor = Stream.Lime, checkedThumbColor = Stream.OnLime))
                    }
                    if (store.autoBackup && health.hasTarget) {
                        Text("Automatic backup is on. Your folder keeps timestamped copies, so older ones remain restorable.", style = T.bodySmall, color = Stream.Muted)
                    }
                    if (health.hasTarget && !health.permissionLost && !health.ok && health.ageDays > 7) {
                        Text("Your last backup is ${health.ageDays} days old. Back up now to keep it current.", style = T.bodySmall, color = Color(0xFFFFB74D))
                    }
                }
                Section("Restore points") {
                    val points = store.backupHistory
                    if (points.isEmpty()) Text("Restore points appear here after your first backup.", style = T.bodySmall)
                    else {
                        Text("Tap one to import it. Merge setting above is used.", style = T.bodySmall, color = Stream.Muted)
                        points.take(8).forEach { p ->
                            val when_ = runCatching { java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(p.time)) }.getOrDefault("")
                            Row(Modifier.fillMaxWidth().glass().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(p.name, style = T.titleMedium)
                                    Text(when_ + if (p.size > 0) " · " + Store.StorageUsage(p.size, 0, 0L, 0L, emptyList()).readable(p.size) else "", style = T.bodySmall)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Pill("Restore", false) {
                                        val bytes = runCatching { ctx.contentResolver.openInputStream(Uri.parse(p.uri))?.use { it.readBytes() } }.getOrNull()
                                        if (bytes == null) msg = "Couldn't read that restore point"
                                        else {
                                            doImport(bytes, store.backupPassword)
                                        }
                                    }
                                    Pill("Forget", false) { store.forgetBackupPoint(p.uri); msg = "Removed restore point" }
                                }
                            }
                        }
                        if (points.size > 8) Text("Showing the 8 most recent of ${points.size}.", style = T.bodySmall, color = Stream.Muted)
                    }
                }
                Section("Manual backup") {
                    Text("Export or import a Sleeve backup (includes card images). Encrypted by default. You can also import old JSON/ZIP backups, .pkpass files, and OSS Card Wallet backups.", style = T.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Export", false, Modifier.weight(1f)) { export.launch(if (store.backupEncrypted) "sleeve-backup-encrypted.zip" else "sleeve-backup.zip") }
                        Pill("Import", false, Modifier.weight(1f)) { import.launch(arrayOf("*/*")) }
                    }
                }
                Section("Export only some cards") {
                    Text("Pick a folder (or single cards) to export. Secrets follow the backup privacy setting.", style = T.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val live = store.liveCards()
                        Chip("All", selectedExportIds == live.map { it.id }.toSet()) { selectedExportIds = if (selectedExportIds.size == live.size) emptySet() else live.map { it.id }.toSet() }
                        store.folders.forEach { f ->
                            val ids = live.filter { it.folderId == f.id }.map { it.id }.toSet()
                            if (ids.isNotEmpty()) Chip(f.name, selectedExportIds.containsAll(ids) && ids.isNotEmpty()) { selectedExportIds = if (selectedExportIds.containsAll(ids)) selectedExportIds - ids else selectedExportIds + ids }
                        }
                        val unfiled = live.filter { c -> store.folders.none { it.id == c.folderId } }.map { it.id }.toSet()
                        if (unfiled.isNotEmpty()) Chip("Unfiled", selectedExportIds.containsAll(unfiled)) { selectedExportIds = if (selectedExportIds.containsAll(unfiled)) selectedExportIds - unfiled else selectedExportIds + unfiled }
                    }
                    Text("${selectedExportIds.size} card(s) selected", style = T.bodySmall, color = if (selectedExportIds.isEmpty()) Stream.Muted else Stream.Lime)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Export selected", false, Modifier.weight(1f)) {
                            if (selectedExportIds.isEmpty()) msg = "Select at least one card first"
                            else { pendingSelectedIds = selectedExportIds; exportSelected.launch("sleeve-selected.zip") }
                        }
                        Pill("Clear", false, Modifier.weight(1f)) { selectedExportIds = emptySet() }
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
                                    DupActionRow("Merge exact duplicates", "Only cards with the same code value/format are auto-merged.", Stream.Lime) {
                                        val n = store.mergeDuplicateCards(); msg = if (n > 0) "Merged $n exact duplicate card(s)." else "No exact duplicate cards to merge."; dupSummary = ""; showDup = false
                                    }
                                    DupActionRow("Remove exact duplicates", "Keep the first exact copy and delete the rest.", Stream.Coral) {
                                        val n = store.clearDuplicateCards(); msg = if (n > 0) "Removed $n exact duplicate card(s)." else "No exact duplicate cards to remove."; dupSummary = ""; showDup = false
                                    }
                                    DupActionRow("Remove duplicate images", "Delete repeated image files (same content hash).", Stream.Lime) {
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
                Section("Storage") {
                    val usage = store.storageUsage()
                    Text("Photos & PDF pages: ${usage.imageCount} file(s), ${usage.readable(usage.totalBytes)}", style = T.bodyMedium)
                    Text("Trashed card images: ${usage.readable(usage.trashBytes)}", style = T.bodySmall)
                    Text("Unused files: ${usage.orphanFiles.size}, ${usage.readable(usage.orphanBytes)}", style = T.bodySmall, color = if (usage.orphanBytes > 0) Color(0xFFFFB74D) else Stream.Muted)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Clean unused", false, Modifier.weight(1f)) {
                            val n = store.cleanOrphans()
                            msg = if (n > 0) "Removed $n unused file(s)" else "Nothing to clean"
                        }
                        Pill("Empty trash", false, Modifier.weight(1f)) {
                            if (store.trashedCount == 0) msg = "Trash is already empty"
                            else { store.emptyTrash(); msg = "Trash emptied" }
                        }
                    }
                    Pill("Re-detect codes in all photos", false, Modifier.fillMaxWidth()) {
                        reDetectMsg = "Scanning…"
                        val n = store.reDetectAllImages { i, total -> reDetectMsg = "Scanning $i/$total…" }
                        reDetectMsg = if (n > 0) "Updated $n card(s) with new codes" else "No new codes found"
                    }
                    if (reDetectMsg.isNotEmpty()) Text(reDetectMsg, style = T.bodySmall, color = Stream.Lime)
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
                    val version = remember {
                        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
                    }
                    Text(if (version.isBlank()) "Sleeve" else "Version $version", style = T.bodyMedium)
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

@Composable
private fun DupActionRow(label: String, desc: String, color: Color, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().glass().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, style = T.bodyMedium, color = color)
        Text(desc, style = T.bodySmall)
    }
}

private fun safeFileName(name: String): String {
    val clean = name.trim().replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").replace(Regex("\\s+"), " ").trim('.', ' ')
    return clean.take(80).ifBlank { "card" }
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
    dir.listFiles()?.forEach { if (it.name.startsWith("cardimg_")) runCatching { it.delete() } }
    val base = safeFileName(card.title.ifBlank { "card" })
    val uris = ArrayList<Uri>()
    if (card.images.isNotEmpty()) {
        card.images.forEachIndexed { idx, name ->
            val src = store.imageFile(card.id, name)
            val bmp = runCatching { BitmapFactory.decodeFile(src.path) }.getOrNull() ?: return@forEachIndexed
            val label = when {
                card.images.size == 1 -> ""
                idx == 0 -> "-front"
                idx == 1 -> "-back"
                else -> "-${idx + 1}"
            }
            val out = java.io.File(dir, "cardimg_${base}${label}.png")
            java.io.FileOutputStream(out).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            uris += androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", out)
        }
    } else if (card.hasCode) {
        val square = card.format in listOf("QR_CODE", "AZTEC", "DATA_MATRIX")
        val bmp = Barcode.renderBitmap(card.value, card.format, 1200, if (square) 1200 else 600)
        if (bmp != null) {
            val out = java.io.File(dir, "cardimg_${base}-code.png")
            java.io.FileOutputStream(out).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            uris += androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", out)
        }
    }
    if (uris.isEmpty()) { shareCardText(ctx, card); return }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    intent.type = "image/*"
    intent.putExtra(Intent.EXTRA_SUBJECT, card.title)
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = android.content.ClipData.newUri(ctx.contentResolver, "Sleeve images", uris[0])
    for (i in 1 until uris.size) intent.clipData?.addItem(android.content.ClipData.Item(uris[i]))
    ctx.startActivity(Intent.createChooser(intent, "Share card images"))
}

private fun pinShortcut(ctx: Context, card: Card): String {
    val mgr = ctx.getSystemService(Context.SHORTCUT_SERVICE) as android.content.pm.ShortcutManager
    if (!mgr.isRequestPinShortcutSupported) return "This launcher doesn't support pinned shortcuts"
    val open = Intent(ctx, MainActivity::class.java)
        .setAction(MainActivity.ACTION_OPEN_CARD)
        .putExtra(MainActivity.EXTRA_CARD_ID, card.id)
    val info = android.content.pm.ShortcutInfo.Builder(ctx, "card-" + card.id)
        .setShortLabel(card.title.ifBlank { "Sleeve card" })
        .setLongLabel(card.title.ifBlank { "Sleeve card" })
        .setIcon(android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_launcher_foreground))
        .setIntent(open)
        .build()
    return runCatching { if (mgr.requestPinShortcut(info, null)) "Shortcut added to Home" else "Shortcut request sent" }
        .getOrDefault("Could not add the shortcut")
}

private fun shareCardPdf(ctx: Context, store: Store, card: Card, includeDetails: Boolean) {
    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
    val base = safeFileName(card.title.ifBlank { "card" })
    val out = java.io.File(dir, "${base}.pdf")
    val doc = android.graphics.pdf.PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    val margin = 40f
    val contentW = pageWidth - margin * 2
    val bottom = pageHeight - margin
    var pageNum = 1
    var page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
    var canvas = page.canvas
    var y = margin
    val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK; isAntiAlias = true }

    fun newPage() {
        doc.finishPage(page)
        pageNum += 1
        page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        canvas = page.canvas
        y = margin
    }
    fun ensure(space: Float) { if (y + space > bottom && y > margin) newPage() }
    fun line(s: String, size: Float = 14f, bold: Boolean = false, gap: Float = 8f) {
        if (s.isBlank()) return
        paint.textSize = size
        paint.typeface = if (bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        ensure(size + gap)
        canvas.drawText(s, margin, y + size, paint)
        y += size + gap
    }
    fun drawBitmapFit(bmp: android.graphics.Bitmap, maxW: Float, maxH: Float, gap: Float = 12f) {
        val scale = minOf(maxW / bmp.width.toFloat(), maxH / bmp.height.toFloat(), 1f)
        val w = bmp.width * scale
        val h = bmp.height * scale
        ensure(h + gap)
        val left = margin + ((maxW - w) / 2f).coerceAtLeast(0f)
        canvas.drawBitmap(bmp, null, android.graphics.RectF(left, y, left + w, y + h), null)
        y += h + gap
    }

    // Images at top (all attached photos), full width for easy printing/reading.
    val bitmaps = card.images.mapNotNull { name ->
        val f = store.imageFile(card.id, name)
        runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()
    }
    bitmaps.forEach { bmp ->
        val usableH = bottom - margin
        val scale = minOf(contentW / bmp.width.toFloat(), usableH / bmp.height.toFloat(), 1f)
        val w = bmp.width * scale
        val h = bmp.height * scale
        if (y + h > bottom && y > margin) newPage()
        // If it still doesn't fit on a fresh page, scale down to the page.
        val fitScale = if (h > usableH) minOf(contentW / bmp.width.toFloat(), usableH / bmp.height.toFloat()) else scale
        val fw = bmp.width * fitScale
        val fh = bmp.height * fitScale
        val left = margin + ((contentW - fw) / 2f).coerceAtLeast(0f)
        canvas.drawBitmap(bmp, null, android.graphics.RectF(left, y, left + fw, y + fh), null)
        y += fh + 12f
    }

    if (includeDetails) {
        if (bitmaps.isNotEmpty()) y += 4f
        line(card.title.ifBlank { "Card" }, 22f, true, 10f)
        if (card.org.isNotBlank()) line(card.org, 13f, false)
        line("Type: ${card.type}", 13f, false)
        if (card.value.isNotBlank()) line("Code (${card.formatLabel}): ${card.value}", 13f, false)
        if (card.expiry.isNotBlank()) line("Expiry: ${card.expiry}", 13f, false)
        if (card.notes.isNotBlank()) line("Notes: ${card.notes}", 12f, false)
        val codeBmp: android.graphics.Bitmap? = if (card.hasCode) {
            val square = card.format in listOf("QR_CODE", "AZTEC", "DATA_MATRIX")
            Barcode.renderBitmap(card.value, card.format, 900, if (square) 900 else 450)
        } else null
        if (codeBmp != null) {
            y += 6f
            drawBitmapFit(codeBmp, contentW, 240f, 8f)
        }
    } else if (bitmaps.isEmpty() && card.hasCode) {
        // Photos-only PDF but no photos: include the code so the PDF isn't empty.
        val codeBmp = run {
            val square = card.format in listOf("QR_CODE", "AZTEC", "DATA_MATRIX")
            Barcode.renderBitmap(card.value, card.format, 900, if (square) 900 else 450)
        }
        if (codeBmp != null) drawBitmapFit(codeBmp, contentW, 260f, 8f)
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
