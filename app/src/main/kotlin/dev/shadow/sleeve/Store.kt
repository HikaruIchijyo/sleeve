package dev.shadow.sleeve

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import java.io.ByteArrayOutputStream
import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A restore point recorded every time a backup is written to a folder/file. */
data class BackupPoint(val name: String, val uri: String, val time: Long, val size: Long = 0L)

/** Local JSON store. No network, no accounts. Same document shape as the Java build. */
class Store(private val ctx: Context) {
    private val file = File(ctx.filesDir, "sleeve.json")
    private val prefs = ctx.getSharedPreferences("sleeve", Context.MODE_PRIVATE)
    var cards by mutableStateOf(listOf<Card>()); private set
    var folders by mutableStateOf(listOf<Folder>()); private set
    var hidePreviews by mutableStateOf(prefs.getBoolean("hide", false)); private set
    var trueBlack by mutableStateOf(prefs.getBoolean("trueBlack", false)); private set
    var autoBackup by mutableStateOf(prefs.getBoolean("autoBackup", false)); private set
    var backupUri by mutableStateOf(prefs.getString("backupUri", "") ?: ""); private set
    var backupFolderUri by mutableStateOf(prefs.getString("backupFolderUri", "") ?: ""); private set
    var lastBackup by mutableStateOf(prefs.getLong("lastBackup", 0L)); private set
    var sortBy by mutableStateOf(prefs.getString("sortBy", "manual") ?: "manual"); private set
    var viewStyle by mutableStateOf(prefs.getString("viewStyle", "stack") ?: "stack"); private set
    var importMerge by mutableStateOf(prefs.getBoolean("importMerge", true)); private set
    var backupEncrypted by mutableStateOf(prefs.getBoolean("backupEncrypted", true)); private set
    var backupPassword by mutableStateOf(prefs.getString("backupPassword", "") ?: ""); private set
    var showCardImages by mutableStateOf(prefs.getBoolean("showCardImages", true)); private set
    var cardBrightness by mutableStateOf(prefs.getString("cardBrightness", "medium") ?: "medium"); private set
    var expiryReminder by mutableStateOf(prefs.getBoolean("expiryReminder", true)); private set
    var reducedMotion by mutableStateOf(prefs.getBoolean("reducedMotion", false)); private set
    var includeSecretsInBackup by mutableStateOf(prefs.getBoolean("includeSecretsInBackup", false)); private set
    var lowBalanceThreshold by mutableStateOf(prefs.getString("lowBalanceThreshold", "10")?.toDoubleOrNull() ?: 10.0); private set
    var lockEnabled by mutableStateOf(prefs.getBoolean("lockEnabled", false)); private set
    var autoLockMinutes by mutableStateOf(prefs.getInt("autoLockMinutes", 1)); private set
    var backupHistory by mutableStateOf(emptyList<BackupPoint>()); private set
    var pinHash by mutableStateOf(prefs.getString("pinHash", "") ?: ""); private set
    var lastTrashed by mutableStateOf<Card?>(null); private set

    /** True while a backup is being written; the UI shows a spinner. */
    var backupBusy by mutableStateOf(false); private set
    /** Last backup failure, shown under the backup controls. Empty when all is well. */
    var lastBackupError by mutableStateOf(""); private set

    private var backupDirty = false
    private var importInProgress = false
    private val backupScope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    private val backupMutex = Mutex()
    private var backupJob: Job? = null

    init {
        runCatching { if (file.exists()) load(JSONObject(file.readText())) }
        backupHistory = runCatching {
            val arr = JSONArray(prefs.getString("backupHistory", "[]") ?: "[]")
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                BackupPoint(o.optString("name"), o.optString("uri"), o.optLong("time"), o.optLong("size"))
            }
        }.getOrDefault(emptyList())
    }

    private fun load(r: JSONObject, merge: Boolean = false) {
        val cs = r.optJSONArray("cards") ?: JSONArray()
        val fs = r.optJSONArray("folders") ?: JSONArray()
        val newCards = (0 until cs.length()).map { Card.fromJson(cs.getJSONObject(it)) }
        val newFolders = (0 until fs.length()).map { fs.getJSONObject(it).let { f -> Folder(f.optString("id"), f.optString("name")) } }
        cards = if (merge) cards + newCards.filter { n -> cards.none { it.id == n.id } } else newCards
        folders = if (merge) folders + newFolders.filter { n -> folders.none { it.id == n.id } } else newFolders
    }

    fun toJson(includeSecrets: Boolean = true, list: List<Card> = cards) = JSONObject().apply {
        put("app", "Sleeve")
        put("cards", JSONArray().also { a -> list.forEach { a.put(it.toJson(includeSecrets)) } })
        put("folders", JSONArray().also { a -> folders.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name)) } })
    }

    private fun save() {
        runCatching { file.writeText(toJson().toString()) }
        scheduleAutoBackup()
    }
    private fun commit(c: List<Card>) { cards = c; save() }

    fun upsert(c: Card) = commit(if (cards.any { it.id == c.id }) cards.map { if (it.id == c.id) c else it } else listOf(c) + cards)
    fun delete(id: String) {
        runCatching { File(ctx.filesDir, "cards/$id").deleteRecursively() }
        commit(cards.filter { it.id != id })
    }
    fun duplicate(c: Card) = upsert(c.copy(id = UUID.randomUUID().toString(), title = c.title + " copy", favourite = false))
    fun toggleFav(c: Card) = upsert(c.copy(favourite = !c.favourite))
    fun move(id: String, delta: Int): Boolean {
        val i = cards.indexOfFirst { it.id == id }; val j = i + delta
        if (i < 0 || j !in cards.indices) return false
        if (sortBy != "manual") setSortOrder("manual")
        commit(cards.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t })
        return true
    }
    fun addFolder(name: String) { if (name.isNotBlank()) { folders = folders + Folder(UUID.randomUUID().toString(), name.trim()); save() } }
    fun setHidePreviewsEnabled(v: Boolean) { hidePreviews = v; prefs.edit().putBoolean("hide", v).apply() }
    fun setTrueBlackEnabled(v: Boolean) { trueBlack = v; prefs.edit().putBoolean("trueBlack", v).apply() }
    fun setSortOrder(v: String) { sortBy = v; prefs.edit().putString("sortBy", v).apply() }
    fun setViewStylePref(v: String) { viewStyle = v; prefs.edit().putString("viewStyle", v).apply() }
    fun setImportMergeEnabled(v: Boolean) { importMerge = v; prefs.edit().putBoolean("importMerge", v).apply() }
    fun setBackupEncryptedEnabled(v: Boolean) { backupEncrypted = v; prefs.edit().putBoolean("backupEncrypted", v).apply() }
    fun setBackupPasswordValue(v: String) { backupPassword = v; prefs.edit().putString("backupPassword", v).apply() }
    fun setShowCardImagesEnabled(v: Boolean) { showCardImages = v; prefs.edit().putBoolean("showCardImages", v).apply() }
    fun setCardBrightnessPref(v: String) { cardBrightness = v; prefs.edit().putString("cardBrightness", v).apply() }
    fun setExpiryReminderEnabled(v: Boolean) { expiryReminder = v; prefs.edit().putBoolean("expiryReminder", v).apply() }
    fun setAutoBackupEnabled(v: Boolean) {
        autoBackup = v; prefs.edit().putBoolean("autoBackup", v).apply()
        if (v) { lastBackupError = ""; scheduleAutoBackup(delayMs = 0) }
    }
    fun setBackupUri(uri: Uri?) {
        backupUri = uri?.toString().orEmpty()
        prefs.edit().putString("backupUri", backupUri).apply()
        lastBackupError = ""
    }
    fun setBackupFolderUri(uri: Uri?) {
        backupFolderUri = uri?.toString().orEmpty()
        prefs.edit().putString("backupFolderUri", backupFolderUri).apply()
        lastBackupError = ""
    }
    fun hasBackupTarget(): Boolean = backupUri.isNotBlank() || backupFolderUri.isNotBlank()

    /** Forgets the backup location and turns automatic backup off. */
    fun disconnectBackupTarget() {
        setBackupUri(null)
        setBackupFolderUri(null)
        setAutoBackupEnabled(false)
        lastBackupError = ""
        verifyMessage = ""
    }

    /**
     * Keeps the picked document/folder across restarts and makes it the active backup target.
     * Returns true when a persistable write grant was actually acquired.
     */
    fun adoptBackupTarget(uri: Uri, folder: Boolean): Boolean {
        val granted = runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.isSuccess && hasPersistedWrite(uri)
        if (folder) setBackupUri(null) else setBackupFolderUri(null)
        if (folder) setBackupFolderUri(uri) else setBackupUri(uri)
        lastBackupError = ""
        // Only switch automatic backup on when the grant survived: otherwise every save would fail.
        setAutoBackupEnabled(granted)
        return granted
    }

    private fun hasPersistedWrite(uri: Uri): Boolean =
        ctx.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }


    // ---- Trash / archive ---------------------------------------------------

    /** Move a card to Trash. The card and its images are kept until Trash is emptied. */
    fun trash(id: String) {
        val c = cards.firstOrNull { it.id == id } ?: return
        lastTrashed = c
        commit(cards.map { if (it.id == id) it.copy(deletedAt = System.currentTimeMillis()) else it })
    }
    fun restore(id: String) {
        if (lastTrashed?.id == id) lastTrashed = null
        commit(cards.map { if (it.id == id) it.copy(deletedAt = 0L) else it })
    }
    /** Puts the most recently trashed card back. Returns it, or null if there was none. */
    fun undoTrash(): Card? {
        val c = lastTrashed ?: return null
        lastTrashed = null
        commit(cards.map { if (it.id == c.id) it.copy(deletedAt = 0L) else it })
        return c
    }
    /** Hides the Undo bar without restoring anything. */
    fun dismissUndo() { lastTrashed = null }
    fun emptyTrash() {        val ids = cards.filter { it.isTrashed }.map { it.id }
        ids.forEach { runCatching { File(ctx.filesDir, "cards/$it").deleteRecursively() } }
        lastTrashed = null
        if (ids.isNotEmpty()) commit(cards.filterNot { it.isTrashed })
    }
    val trashedCount: Int get() = cards.count { it.isTrashed }
    fun liveCards(): List<Card> = cards.filterNot { it.isTrashed }
    fun trashedCards(): List<Card> = cards.filter { it.isTrashed }.sortedByDescending { it.deletedAt }

    /** Write the document without triggering an automatic backup (for lightweight bookkeeping). */
    private fun persistOnly() { runCatching { file.writeText(toJson().toString()) } }
    private fun commitQuiet(c: List<Card>) { cards = c; persistOnly() }

    // ---- Recents -----------------------------------------------------------

    /** Marks a card as used (opened, code shown or copied). */
    fun touchUsed(id: String) {
        val c = cards.firstOrNull { it.id == id } ?: return
        if (c.isTrashed) return
        commitQuiet(cards.map { if (it.id == id) it.copy(lastUsed = System.currentTimeMillis()) else it })
    }
    fun recentCards(limit: Int = 8): List<Card> =
        cards.filterNot { it.isTrashed }.filter { it.lastUsed > 0L }
            .sortedByDescending { it.lastUsed }.take(limit)

    // ---- Preferences added with the vault/backup work ----------------------

    fun setReducedMotionEnabled(v: Boolean) { reducedMotion = v; prefs.edit().putBoolean("reducedMotion", v).apply() }
    fun setIncludeSecretsInBackupEnabled(v: Boolean) { includeSecretsInBackup = v; prefs.edit().putBoolean("includeSecretsInBackup", v).apply() }
    fun setAppLockEnabled(v: Boolean) { lockEnabled = v; prefs.edit().putBoolean("lockEnabled", v).apply() }
    fun setAutoLockTimeout(v: Int) { autoLockMinutes = v.coerceIn(0, 120); prefs.edit().putInt("autoLockMinutes", autoLockMinutes).apply() }
    var unlockMethod by mutableStateOf(prefs.getString("unlockMethod", "") ?: ""); private set
    fun setUnlockMethodPref(v: String) { unlockMethod = v; prefs.edit().putString("unlockMethod", v).apply() }
    /** "device", "pin" or "both"; falls back to PIN when one is set, device lock otherwise. */
    fun effectiveUnlockMethod(): String = unlockMethod.ifBlank { if (hasPin()) "pin" else "device" }
    fun setLowBalancePref(v: Double) { lowBalanceThreshold = v.coerceAtLeast(0.0); prefs.edit().putString("lowBalanceThreshold", lowBalanceThreshold.toString()).apply() }

    // ---- PIN / app lock ----------------------------------------------------

    fun hasPin(): Boolean = pinHash.isNotBlank()
    /** Stores a salted, iterated SHA-256 of the PIN. A blank PIN removes it. */
    fun setPin(pin: String) {
        if (pin.isBlank()) {
            pinHash = ""; prefs.edit().putString("pinHash", "").apply(); return
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val value = Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + hashPin(pin, salt)
        pinHash = value; prefs.edit().putString("pinHash", value).apply()
    }
    fun verifyPin(pin: String): Boolean = runCatching {
        val parts = pinHash.split(":", limit = 2)
        parts.size == 2 && hashPin(pin, Base64.decode(parts[0], Base64.NO_WRAP)) == parts[1]
    }.getOrDefault(false)
    private fun hashPin(pin: String, salt: ByteArray): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        var h = pin.toByteArray() + salt
        repeat(12_000) { h = md.digest(h) }
        return h.joinToString("") { "%02x".format(it) }
    }

    // ---- Per-card lock / vault summary -------------------------------------

    fun setCardLocked(id: String, locked: Boolean) {
        val c = cards.firstOrNull { it.id == id } ?: return
        if (c.locked == locked) return
        upsert(c.copy(locked = locked))
    }
    fun toggleCardLock(id: String) {
        val c = cards.firstOrNull { it.id == id } ?: return
        upsert(c.copy(locked = !c.locked))
    }
    fun lockedCardCount(): Int = cards.count { !it.isTrashed && it.locked }
    fun secretCardCount(): Int = cards.count { !it.isTrashed && it.hasSecrets }
    fun secretFieldCount(): Int = cards.filterNot { it.isTrashed }.sumOf { c -> c.fields.count { it.secret && it.value.isNotBlank() } }
    fun secretFreeCardCount(): Int = cards.count { !it.isTrashed && !it.hasSecrets && !it.locked }
    fun claimedCards(): List<Card> = cards.filterNot { it.isTrashed }

    // ---- Balance -----------------------------------------------------------

    fun setCardBalance(id: String, value: Double?, currency: String? = null) {
        val c = cards.firstOrNull { it.id == id } ?: return
        val enabled = value != null
        upsert(c.copy(balance = value ?: c.balance, balanceEnabled = enabled, currency = currency?.ifBlank { c.currency } ?: c.currency))
    }
    fun lowBalanceCards(): List<Card> = liveCards().filter { it.hasBalance && it.balance <= lowBalanceThreshold }

    // ---- Code view controls ------------------------------------------------

    fun setCodeView(id: String, rotate: Int? = null, invert: Boolean? = null, scale: Float? = null) {
        val c = cards.firstOrNull { it.id == id } ?: return
        val r = rotate?.let { ((it % 360) + 360) % 360 } ?: c.codeRotate
        val s = (scale ?: c.codeScale).coerceIn(0.6f, 2f)
        if (r == c.codeRotate && (invert ?: c.codeInvert) == c.codeInvert && s == c.codeScale) return
        commitQuiet(cards.map {
            if (it.id == id) it.copy(codeRotate = r, codeInvert = invert ?: c.codeInvert, codeScale = s) else it
        })
    }

    // ---- Backup history / health ------------------------------------------

    private fun persistBackupHistory() {
        val arr = JSONArray()
        backupHistory.forEach {
            arr.put(JSONObject().put("name", it.name).put("uri", it.uri).put("time", it.time).put("size", it.size))
        }
        prefs.edit().putString("backupHistory", arr.toString()).apply()
    }
    private fun recordBackupPoint(name: String, uri: String, size: Long) {
        if (uri.isBlank()) return
        val point = BackupPoint(name.ifBlank { "Sleeve backup" }, uri, System.currentTimeMillis(), size)
        backupHistory = (listOf(point) + backupHistory.filterNot { it.uri == uri }).take(20)
        persistBackupHistory()
    }
    fun forgetBackupPoint(uri: String) {
        backupHistory = backupHistory.filterNot { it.uri == uri }
        persistBackupHistory()
    }

    data class BackupHealth(
        val hasTarget: Boolean,
        val reachable: Boolean,
        val permissionLost: Boolean,
        val ageDays: Int,
        val ok: Boolean,
        val label: String,
    )

    fun backupHealth(): BackupHealth {
        val target = hasBackupTarget()
        if (!target) return BackupHealth(false, false, false, -1, false, "No backup target set")
        val folderOk = backupFolderUri.isNotBlank() && canWriteTo(Uri.parse(backupFolderUri))
        val fileOk = backupUri.isNotBlank() && canWriteTo(Uri.parse(backupUri))
        val reachable = folderOk || fileOk
        val permissionLost = !reachable
        val ageDays = if (lastBackup <= 0L) -1 else ((System.currentTimeMillis() - lastBackup) / 86_400_000L).toInt()
        val ok = reachable && lastBackup > 0L && ageDays <= 7
        val label = when {
            permissionLost -> "Backup location needs access"
            lastBackup <= 0L -> "Never backed up"
            ageDays <= 0 -> "Backed up today"
            ageDays == 1 -> "Backed up yesterday"
            ageDays <= 7 -> "Backed up $ageDays days ago"
            else -> "Last backup $ageDays days ago"
        }
        return BackupHealth(true, reachable, permissionLost, ageDays, ok, label)
    }

    /**
     * Checks the persisted grant first: a SAF tree grant is held on the tree URI, and opening a
     * tree URI directly always fails, so probing the stream alone produced false "permission lost".
     */
    private fun canWriteTo(uri: Uri): Boolean {
        val held = ctx.contentResolver.persistedUriPermissions.filter { it.isWritePermission }
        val key = uri.toString()
        if (held.any { it.uri == uri || (DocumentsContract.isTreeUri(it.uri) && key.startsWith(it.uri.toString())) }) {
            return true
        }
        // No grant on record: only a plain document can be probed without a false negative.
        if (DocumentsContract.isTreeUri(uri)) return false
        return runCatching { ctx.contentResolver.openFileDescriptor(uri, "rw")?.use { true } ?: false }.getOrDefault(false)
    }


    // ---- Storage -----------------------------------------------------------

    data class StorageUsage(
        val totalBytes: Long,
        val imageCount: Int,
        val trashBytes: Long,
        val orphanBytes: Long,
        val orphanFiles: List<File>,
    ) {
        fun readable(bytes: Long): String = when {
            bytes >= 1_000_000_000 -> String.format(Locale.getDefault(), "%.1f GB", bytes / 1_000_000_000.0)
            bytes >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
            bytes >= 1_000 -> String.format(Locale.getDefault(), "%.0f kB", bytes / 1_000.0)
            else -> "$bytes B"
        }
    }

    fun storageUsage(): StorageUsage {
        val root = File(ctx.filesDir, "cards")
        var total = 0L; var count = 0
        root.listFiles()?.forEach { dir -> dir.listFiles()?.forEach { f -> if (f.isFile) { total += f.length(); count++ } } }
        val known = cards.flatMap { c -> c.images.map { imageFile(c.id, it).absolutePath } }.toHashSet()
        var orphanBytes = 0L
        val orphanFiles = mutableListOf<File>()
        root.listFiles()?.forEach { dir -> dir.listFiles()?.forEach { f ->
            if (f.isFile && f.absolutePath !in known) { orphanBytes += f.length(); orphanFiles += f }
        } }
        val trashBytes = cards.filter { it.isTrashed }.sumOf { c -> c.images.sumOf { imageFile(c.id, it).length() } }
        return StorageUsage(total, count, trashBytes, orphanBytes, orphanFiles.sortedByDescending { it.length() })
    }

    /** Deletes image files no card references and empty card folders. */
    fun cleanOrphans(): Int {
        var removed = 0
        storageUsage().orphanFiles.forEach { f -> if (runCatching { f.delete() }.getOrDefault(false)) removed++ }
        File(ctx.filesDir, "cards").listFiles()?.forEach { d ->
            if (d.isDirectory && (d.listFiles()?.isEmpty() ?: false)) runCatching { d.delete() }
        }
        return removed
    }

    /** Re-reads every image on every card and adds any codes not already on the card. */
    fun reDetectAllImages(onProgress: (Int, Int) -> Unit = { _, _ -> }): Int {
        val withImages = cards.filterNot { it.isTrashed }.filter { it.images.isNotEmpty() }
        var updated = 0
        withImages.forEachIndexed { idx, c ->
            onProgress(idx, withImages.size)
            var entries = c.allCodes.toMutableList()
            var changed = false
            c.images.forEach { name ->
                decodeImageCodes(c.id, name).forEach { s ->
                    if (entries.none { it.format == s.format && it.value == s.value }) {
                        entries += CodeEntry(s.format, s.value); changed = true
                    }
                }
            }
            if (changed) { upsert(c.withCodes(entries)); updated++ }
        }
        onProgress(withImages.size, withImages.size)
        return updated
    }

    /** Picks the palette way nearest to the card's front photo so the accent matches it. */
    fun autoStyleFromPhoto(id: String): Int? {
        val c = cards.firstOrNull { it.id == id } ?: return null
        val img = primaryImageFile(c) ?: return null
        val bmp = runCatching { android.graphics.BitmapFactory.decodeFile(img.path) }.getOrNull() ?: return null
        val (r, g, b) = try { dominantColor(bmp) } finally { bmp.recycle() }
        var best = 0; var bestD = Double.MAX_VALUE
        Stream.Ways.forEachIndexed { i, w ->
            val cr = (w.a.red * 255).toInt(); val cg = (w.a.green * 255).toInt(); val cb = (w.a.blue * 255).toInt()
            val d = ((r - cr) * (r - cr) + (g - cg) * (g - cg) + (b - cb) * (b - cb)).toDouble()
            if (d < bestD) { bestD = d; best = i }
        }
        upsert(c.copy(style = best))
        return best
    }

    private fun dominantColor(bmp: Bitmap): Triple<Int, Int, Int> {
        val w = bmp.width; val h = bmp.height
        if (w <= 0 || h <= 0) return Triple(128, 128, 128)
        val step = maxOf(1, minOf(w, h) / 40)
        var rs = 0.0; var gs = 0.0; var bs = 0.0; var n = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = bmp.getPixel(x, y)
                val a = android.graphics.Color.alpha(p)
                if (a > 200) {
                    val r = android.graphics.Color.red(p)
                    val g = android.graphics.Color.green(p)
                    val b = android.graphics.Color.blue(p)
                    // Skip near-white and near-black so the accent comes from the artwork.
                    val lum = (r * 299 + g * 587 + b * 114) / 1000
                    if (lum in 25..235) { rs += r; gs += g; bs += b; n++ }
                }
                x += step
            }
            y += step
        }
        return if (n == 0) Triple(128, 128, 128) else Triple((rs / n).toInt(), (gs / n).toInt(), (bs / n).toInt())
    }
    fun lastBackupText(): String {
        if (lastBackup <= 0L) return "Never"
        return runCatching { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(lastBackup)) }.getOrDefault("Never")
    }
    fun backupNow(): Boolean {
        backupJob?.cancel()
        val result = writeBackupToBestTarget()
        lastBackupError = result.exceptionOrNull()?.let { readableBackupError(it) }.orEmpty()
        if (result.isSuccess) { backupDirty = false; verifyMessage = "" }
        return result.isSuccess
    }

    /** Manual backup off the main thread. Watch [backupBusy] and [lastBackupError] from the UI. */
    fun backupNowAsync() {
        backupJob?.cancel()
        backupJob = backupScope.launch {
            backupMutex.withLock {
                backupBusy = true
                try {
                    val result = writeBackupToBestTarget()
                    lastBackupError = result.exceptionOrNull()?.let { readableBackupError(it) }.orEmpty()
                    if (result.isSuccess) { backupDirty = false; verifyMessage = "" }
                } finally {
                    backupBusy = false
                }
            }
        }
    }
    private fun backupPass(): String = backupPassword.ifBlank { "sleeve-default-backup-key-v1" }

    fun exportBytes(): ByteArray {
        val plain = exportZipBytes()
        return if (backupEncrypted) encryptBackup(plain, backupPass()) else plain
    }
    private fun backupBytes(): ByteArray = exportBytes()

    /** ZIP backup containing backup.json + all card images/PDF-page images. */
    fun exportZipBytes(): ByteArray = zipBytesFor(cards)

    /** ZIP backup containing only the given cards (selective export). */
    fun exportZipBytesFor(ids: Set<String>): ByteArray = zipBytesFor(cards.filter { it.id in ids })

    private fun zipBytesFor(list: List<Card>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            z.putNextEntry(ZipEntry("backup.json"))
            z.write(toJson(includeSecretsInBackup, list).toString(2).toByteArray())
            z.closeEntry()
            list.forEach { c ->
                c.images.forEach { name ->
                    val f = imageFile(c.id, name)
                    if (f.exists()) {
                        runCatching {
                            z.putNextEntry(ZipEntry("images/${c.id}/$name"))
                            f.inputStream().use { it.copyTo(z) }
                            z.closeEntry()
                        }
                    }
                }
            }
        }
        return bos.toByteArray()
    }

    /** Selective export, encrypted according to the backup settings. */
    fun exportBytesFor(ids: Set<String>): ByteArray {
        val plain = exportZipBytesFor(ids)
        return if (backupEncrypted) encryptBackup(plain, backupPass()) else plain
    }
    private fun markBackedUp() {
        lastBackup = System.currentTimeMillis()
        prefs.edit().putLong("lastBackup", lastBackup).apply()
    }

    /** Debounced automatic backup, called after every mutation. */
    private fun scheduleAutoBackup(delayMs: Long = 1200) {
        if (!autoBackup || !hasBackupTarget() || importInProgress) return
        backupDirty = true
        backupJob?.cancel()
        backupJob = backupScope.launch {
            if (delayMs > 0) delay(delayMs)
            runScheduledBackup()
        }
    }

    private suspend fun runScheduledBackup() {
        backupMutex.withLock {
            if (!autoBackup || !hasBackupTarget() || importInProgress) return@withLock
            backupBusy = true
            try {
                val result = writeBackupToBestTarget()
                lastBackupError = result.exceptionOrNull()?.let { readableBackupError(it) }.orEmpty()
                if (result.isSuccess) backupDirty = false
            } finally {
                backupBusy = false
            }
        }
    }

    /** Writes a pending backup right now, e.g. when the app goes to the background. */
    fun flushBackup() {
        if (!autoBackup || !hasBackupTarget() || !backupDirty) return
        backupJob?.cancel()
        backupScope.launch { runScheduledBackup() }
    }

    private fun writeBackupToBestTarget(): Result<Unit> {
        var firstError: Throwable? = null
        if (backupFolderUri.isNotBlank()) {
            val r = runCatching { backupToFolder(Uri.parse(backupFolderUri), silent = true) }
            if (r.isSuccess) return Result.success(Unit)
            firstError = r.exceptionOrNull()
        }
        if (backupUri.isNotBlank()) {
            val r = runCatching { backupToUri(Uri.parse(backupUri), silent = true) }
            if (r.isSuccess) return Result.success(Unit)
            return Result.failure(r.exceptionOrNull() ?: firstError ?: IllegalStateException("Backup failed."))
        }
        return Result.failure(firstError ?: IllegalStateException("Choose a backup folder first."))
    }

    private fun readableBackupError(t: Throwable): String = when (t) {
        is SecurityException -> "Sleeve lost access to the backup location. Choose it again."
        is java.io.FileNotFoundException -> "The backup location is no longer available. Choose it again."
        is IllegalArgumentException -> "That backup location can't be written to. Choose another folder."
        else -> t.message?.takeIf { it.isNotBlank() } ?: "Backup failed. Try choosing the folder again."
    }

    /** Re-reads the newest backup and checks that it parses. Runs on the caller's thread. */
    fun verifyLatestBackup(): String {
        val point = backupHistory.firstOrNull() ?: return "No backups to verify yet."
        val bytes = runCatching {
            ctx.contentResolver.openInputStream(Uri.parse(point.uri))?.use { it.readBytes() }
        }.getOrNull() ?: return "Couldn't read ${point.name}. Choose the backup folder again."
        val preview = previewBackupBytes(bytes, backupPassword)
            ?: return "${point.name} can't be read as a Sleeve backup."
        if (preview.needsPassword) return "${point.name} is encrypted. Set the backup password to verify it."
        return "Verified ${point.name}: ${preview.cards} card(s), ${preview.images} image(s)."
    }

    /** Same as [verifyLatestBackup] but off the main thread; watch [verifyBusy] and [verifyMessage]. */
    var verifyMessage by mutableStateOf(""); private set
    var verifyBusy by mutableStateOf(false); private set

    fun verifyLatestBackupAsync() {
        if (verifyBusy) return
        verifyMessage = ""
        verifyBusy = true
        backupScope.launch {
            val text = runCatching { verifyLatestBackup() }
                .getOrElse { readableBackupError(it) }
            verifyMessage = text
            verifyBusy = false
        }
    }

    /** Writes bytes with the most compatible truncating mode the provider supports. */
    private fun writeBytes(uri: Uri, bytes: ByteArray) {
        var last: Throwable? = null
        for (mode in listOf("rwt", "wt", "w")) {
            try {
                val out = ctx.contentResolver.openOutputStream(uri, mode) ?: error("This location can't be opened for writing.")
                out.use { it.write(bytes); it.flush() }
                return
            } catch (t: Throwable) { last = t }
        }
        throw last ?: IllegalStateException("This location can't be written to.")
    }

    private fun backupToUri(uri: Uri, silent: Boolean) {
        val bytes = backupBytes()
        writeBytes(uri, bytes)
        markBackedUp()
        recordBackupPoint(uri.lastPathSegment ?: "Sleeve backup", uri.toString(), bytes.size.toLong())
    }

    private fun backupToFolder(folderUri: Uri, silent: Boolean) {
        val ext = if (backupEncrypted) "sleeve" else "zip"
        val name = "sleeve-backup-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + "." + ext
        val mime = if (backupEncrypted) "application/octet-stream" else "application/zip"
        val parent = if (DocumentsContract.isTreeUri(folderUri)) {
            DocumentsContract.buildDocumentUriUsingTree(folderUri, DocumentsContract.getTreeDocumentId(folderUri))
        } else {
            folderUri
        }
        val docUri = DocumentsContract.createDocument(ctx.contentResolver, parent, mime, name)
            ?: error("Couldn't create a backup file in that folder.")
        val bytes = backupBytes()
        try {
            writeBytes(docUri, bytes)
        } catch (t: Throwable) {
            runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, docUri) }
            throw t
        }
        markBackedUp()
        recordBackupPoint(name, docUri.toString(), bytes.size.toLong())
    }


    data class DuplicateReport(
        val exactCardGroups: List<List<Card>>,
        val possibleCardGroups: List<List<Card>>,
        val imageGroups: List<List<Pair<Card, String>>>,
    ) {
        val cardGroups: List<List<Card>> get() = exactCardGroups + possibleCardGroups
    }

    private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun imageHash(cardId: String, name: String): String? {
        val f = imageFile(cardId, name)
        if (!f.exists()) return null
        return runCatching {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            f.inputStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            f.length().toString() + ":" + md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    fun duplicateReport(): DuplicateReport {
        // Exact card duplicates: same normalized code value+format.
        val byCode = cards.filter { it.hasCode }
            .groupBy { c -> (c.primaryCode?.format ?: c.format) + "|" + norm(c.primaryCode?.value ?: c.value) }
            .values.filter { it.size > 1 }.map { it.toList() }

        // Possible duplicates: same title/org/type only when another strong signal matches.
        val byName = cards.filter { it.title.isNotBlank() }
            .groupBy { c -> listOf(norm(c.title), norm(c.org), norm(c.type)).joinToString("|") }
            .values.filter { g -> g.size > 1 }
        val possible = mutableListOf<List<Card>>()
        byName.forEach { group ->
            for (i in group.indices) for (j in i + 1 until group.size) {
                val a = group[i]; val b = group[j]
                val sameCode = a.hasCode && b.hasCode && norm(a.displayValue) == norm(b.displayValue) && a.displayFormat == b.displayFormat
                val sameExpiry = a.expiry.isNotBlank() && norm(a.expiry) == norm(b.expiry)
                val sameNumber = a.fields.any { af -> af.value.isNotBlank() && b.fields.any { bf -> norm(af.label) == norm(bf.label) && norm(af.value) == norm(bf.value) } }
                val sharedImage = a.images.isNotEmpty() && b.images.isNotEmpty() && a.images.any { an -> b.images.any { bn -> imageHash(a.id, an) != null && imageHash(a.id, an) == imageHash(b.id, bn) } }
                if (sameCode || (sameExpiry && sameNumber) || sharedImage) {
                    val existing = possible.indexOfFirst { p -> p.any { it.id == a.id } || p.any { it.id == b.id } }
                    if (existing >= 0) {
                        val merged = (possible[existing] + listOf(a, b)).distinctBy { it.id }
                        possible[existing] = merged
                    } else possible += listOf(a, b)
                }
            }
        }
        val exactCardGroups = byCode.distinctBy { g -> g.map { it.id }.sorted().joinToString(",") }
        val possibleCardGroups = possible
            .map { g -> g.distinctBy { it.id } }
            .filter { g -> g.size > 1 }
            .distinctBy { g -> g.map { it.id }.sorted().joinToString(",") }
            .filterNot { g -> exactCardGroups.any { e -> e.map { it.id }.sorted() == g.map { it.id }.sorted() } }

        val seen = mutableMapOf<String, MutableList<Pair<Card, String>>>()
        cards.forEach { c ->
            c.images.forEach { name ->
                val f = imageFile(c.id, name)
                if (!f.exists()) return@forEach
                val key = imageHash(c.id, name) ?: return@forEach
                seen.getOrPut(key) { mutableListOf() }.add(c to name)
            }
        }
        val imageGroups = seen.values.filter { it.size > 1 }.map { it.toList() }
        return DuplicateReport(exactCardGroups, possibleCardGroups, imageGroups)
    }

    /** Cards that look like the given one: same code payload, or same title+org. Used before saving. */
    fun similarCards(candidate: Card, excludeId: String = ""): List<Card> = cards.filterNot { it.isTrashed }.filter { c ->
        c.id != excludeId && c.id != candidate.id && (
            (candidate.hasCode && c.hasCode && c.displayFormat == candidate.displayFormat && norm(c.displayValue) == norm(candidate.displayValue)) ||
                (norm(candidate.title).isNotBlank() && norm(c.title) == norm(candidate.title) && norm(c.org) == norm(candidate.org))
            )
    }

    fun folderName(id: String): String = folders.firstOrNull { it.id == id }?.name ?: "Unfiled"

    fun findDuplicateCards(): List<String> = duplicateReport().exactCardGroups.map { g -> "Exact duplicate: ${g.joinToString { it.title }}" } +
        duplicateReport().possibleCardGroups.map { g -> "Possible duplicate: ${g.joinToString { it.title }}" }
    fun findDuplicateImages(): List<String> = duplicateReport().imageGroups.map { g -> "Duplicate image: ${g.joinToString { (c, n) -> "${c.title}:$n" }}" }

    fun mergeDuplicateCards(): Int {
        val report = duplicateReport()
        if (report.exactCardGroups.isEmpty()) return 0
        var removed = 0
        val all = cards.toMutableList()
        report.exactCardGroups.forEach { group ->
            val live = group.mapNotNull { g -> all.firstOrNull { it.id == g.id } }
            if (live.size < 2) return@forEach
            val keep = live.first()
            var merged = keep
            live.drop(1).forEach { dup ->
                merged = merged.copy(
                    title = merged.title.ifBlank { dup.title },
                    org = merged.org.ifBlank { dup.org },
                    value = merged.value.ifBlank { dup.value },
                    format = if (merged.value.isBlank()) dup.format else merged.format,
                    type = merged.type.ifBlank { dup.type },
                    notes = if (merged.notes.isBlank()) dup.notes else if (dup.notes.isBlank() || merged.notes.contains(dup.notes)) merged.notes else merged.notes + "\n" + dup.notes,
                    expiry = merged.expiry.ifBlank { dup.expiry },
                    folderId = merged.folderId.ifBlank { dup.folderId },
                    favourite = merged.favourite || dup.favourite,
                    images = (merged.images + dup.images.filter { it !in merged.images }).distinct(),
                    fields = (merged.fields + dup.fields.filter { f -> merged.fields.none { it.label == f.label && it.value == f.value } }).distinct(),
                    codes = (merged.allCodes + dup.allCodes).distinctBy { it.format + "|" + it.value }
                )
                // move image files from dup to keep
                dup.images.forEach { name ->
                    val src = imageFile(dup.id, name)
                    val dst = imageFile(keep.id, name)
                    if (src.exists() && !dst.exists()) {
                        dst.parentFile?.mkdirs()
                        runCatching { src.copyTo(dst, overwrite = false) }
                    }
                }
                runCatching { File(ctx.filesDir, "cards/${dup.id}").deleteRecursively() }
                all.removeAll { it.id == dup.id }
                removed++
            }
            val idx = all.indexOfFirst { it.id == keep.id }
            if (idx >= 0) all[idx] = merged
        }
        if (removed > 0) commit(all)
        return removed
    }

    fun clearDuplicateCards(): Int {
        val report = duplicateReport()
        if (report.exactCardGroups.isEmpty()) return 0
        val toDelete = linkedSetOf<String>()
        report.exactCardGroups.forEach { g -> g.drop(1).forEach { toDelete += it.id } }
        if (toDelete.isEmpty()) return 0
        toDelete.forEach { id -> runCatching { File(ctx.filesDir, "cards/$id").deleteRecursively() } }
        commit(cards.filter { it.id !in toDelete })
        return toDelete.size
    }

    fun removeDuplicateImages(): Int {
        val report = duplicateReport()
        if (report.imageGroups.isEmpty()) return 0
        var removed = 0
        val updated = cards.map { c ->
            var imgs = c.images.toList()
            report.imageGroups.forEach { group ->
                group.drop(1).forEach { (card, name) ->
                    if (card.id == c.id && name in imgs && imgs.size > 1) {
                        imgs = imgs.filterNot { it == name }
                        runCatching { imageFile(c.id, name).delete() }
                        removed++
                    }
                }
            }
            c.copy(images = imgs)
        }
        if (removed > 0) commit(updated)
        return removed
    }

    fun sortedCards(): List<Card> {
        val live = cards.filterNot { it.isTrashed }
        return when (sortBy) {
            "newest" -> live.sortedByDescending { it.created }
            "name" -> live.sortedBy { it.title.lowercase() }
            "favourites" -> live.sortedWith(compareByDescending<Card> { it.favourite }.thenByDescending { it.created })
            "recent" -> live.sortedByDescending { it.lastUsed }
            "expiry" -> live.sortedWith(compareBy<Card> { it.expiryDays ?: Int.MAX_VALUE }.thenBy { it.title.lowercase() })
            else -> live
        }
    }

    fun imageFile(cardId: String, name: String): File = File(ctx.filesDir, "cards/$cardId/$name")
    fun primaryImageFile(card: Card): File? = card.images.firstOrNull()?.let { imageFile(card.id, it) }
    fun frontImageFile(card: Card): File? {
        val img = primaryImageFile(card) ?: return null
        return when (card.frontMode) {
            "color" -> null
            "photo" -> img
            else -> if (showCardImages) img else null
        }
    }

    fun addImageFromUri(cardId: String, uri: Uri): String? = runCatching {
        val dir = File(ctx.filesDir, "cards/$cardId").apply { mkdirs() }
        val name = "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return null
        val scaled = scaleBitmap(bmp, 1600)
        FileOutputStream(File(dir, name)).use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        save()
        name
    }.getOrNull()

    fun importPdf(cardId: String, uri: Uri): List<String> = runCatching {
        val dir = File(ctx.filesDir, "cards/$cardId").apply { mkdirs() }
        val pfd: ParcelFileDescriptor = ctx.contentResolver.openFileDescriptor(uri, "r") ?: return emptyList()
        val renderer = PdfRenderer(pfd)
        val out = mutableListOf<String>()
        val maxPages = minOf(renderer.pageCount, 10)
        for (i in 0 until maxPages) {
            val page = renderer.openPage(i)
            val w = (page.width * 2).coerceAtMost(1600)
            val h = (page.height * (w.toFloat() / page.width)).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            val name = "pdf_${System.currentTimeMillis()}_${i}.jpg"
            FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bmp.recycle()
            out += name
        }
        renderer.close(); pfd.close()
        save()
        out
    }.getOrDefault(emptyList())

    fun removeImage(cardId: String, name: String) {
        runCatching { imageFile(cardId, name).delete() }
        save()
    }

    fun replaceImage(cardId: String, name: String, bmp: Bitmap): Boolean = runCatching {
        val f = imageFile(cardId, name)
        f.parentFile?.mkdirs()
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        save()
        true
    }.getOrDefault(false)

    fun decodeImageCode(cardId: String, name: String): Barcode.Scanned? = decodeImageCodes(cardId, name).firstOrNull()

    fun decodeImageCodes(cardId: String, name: String): List<Barcode.Scanned> = runCatching {
        val f = imageFile(cardId, name)
        if (!f.exists()) return emptyList()
        val bmp = android.graphics.BitmapFactory.decodeFile(f.path) ?: return emptyList()
        try { Barcode.decodeAll(bmp) } finally { bmp.recycle() }
    }.getOrDefault(emptyList())

    fun decodeCodesFromUri(uri: Uri): List<Barcode.Scanned> = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            val bmp = android.graphics.BitmapFactory.decodeStream(input) ?: return emptyList()
            try { Barcode.decodeAll(bmp) } finally { bmp.recycle() }
        } ?: emptyList()
    }.getOrDefault(emptyList())

    private fun scaleBitmap(src: Bitmap, max: Int): Bitmap {
        val w = src.width; val h = src.height; val m = maxOf(w, h)
        if (m <= max) return src
        val scale = max.toFloat() / m.toFloat()
        return Bitmap.createScaledBitmap(src, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
    }

    private fun encryptBackup(plain: ByteArray, password: String): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = pbkdf2(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val enc = cipher.doFinal(plain)
        val obj = JSONObject()
            .put("app", "Sleeve")
            .put("encrypted", true)
            .put("v", 1)
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(enc, Base64.NO_WRAP))
        return obj.toString(2).toByteArray()
    }

    private fun decryptBackup(text: String, password: String): String {
        val o = JSONObject(text)
        val salt = Base64.decode(o.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(o.getString("iv"), Base64.NO_WRAP)
        val data = Base64.decode(o.getString("data"), Base64.NO_WRAP)
        val key = pbkdf2(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data))
    }

    private fun pbkdf2(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun isEncryptedBackup(text: String): Boolean = runCatching {
        val o = JSONObject(text.trim().removePrefix("\ufeff")); o.optBoolean("encrypted", false)
    }.getOrDefault(false)

    fun importJson(text: String, merge: Boolean = true, password: String = ""): Boolean = runCatching {
        val clean = text.trim().removePrefix("\ufeff")
        val plain = if (isEncryptedBackup(clean)) {
            val candidates = buildList { if (password.isNotBlank()) add(password); add("sleeve-default-backup-key-v1") }
            candidates.firstNotNullOfOrNull { pass -> runCatching { decryptBackup(clean, pass) }.getOrNull() } ?: return false
        } else clean
        load(JSONObject(plain), merge = merge)
        save()
    }.isSuccess


    private fun decryptBackupToBytes(text: String, password: String): ByteArray {
        val o = JSONObject(text)
        val salt = Base64.decode(o.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(o.getString("iv"), Base64.NO_WRAP)
        val data = Base64.decode(o.getString("data"), Base64.NO_WRAP)
        val key = pbkdf2(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(data)
    }

    data class BackupPreview(val kind: String, val cards: Int, val images: Int, val encrypted: Boolean, val needsPassword: Boolean)

    fun previewBackupBytes(bytes: ByteArray, password: String = ""): BackupPreview? = runCatching {
        var raw = bytes
        val asText = runCatching { raw.decodeToString().trim().removePrefix("\ufeff") }.getOrNull()
        val encrypted = asText != null && isEncryptedBackup(asText)
        if (encrypted) {
            if (password.isBlank()) return BackupPreview("Sleeve backup", 0, 0, encrypted = true, needsPassword = true)
            raw = decryptBackupToBytes(asText!!, password)
        }
        val isZip = raw.size >= 2 && raw[0] == 'P'.code.toByte() && raw[1] == 'K'.code.toByte()
        if (isZip) {
            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(raw.inputStream()).use { z -> generateSequence { z.nextEntry }.forEach { e -> if (!e.isDirectory) entries[e.name] = z.readBytes() } }
            val backupJson = entries["backup.json"] ?: entries["sleeve.json"]
            if (backupJson != null) {
                val o = JSONObject(backupJson.decodeToString().trim().removePrefix("\ufeff"))
                val nCards = (o.optJSONArray("cards") ?: JSONArray()).length()
                val nImgs = entries.keys.count { it.startsWith("images/") }
                return BackupPreview("Sleeve backup", nCards, nImgs, encrypted, false)
            }
            // OSS backup / pkpass
            val hasPass = entries.containsKey("pass.json")
            if (hasPass) return BackupPreview("Apple Wallet pass", 1, 0, false, false)
            // count OSS docs
            var docs = 0
            entries.filterKeys { it.endsWith("/data.json") || it == "data.json" }.forEach { (_, b) ->
                val o = runCatching { JSONObject(b.decodeToString()) }.getOrNull() ?: return@forEach
                if (o.has("pages") || o.has("name")) docs++
            }
            if (docs == 0) {
                entries.filterKeys { it.endsWith(".json") && it != "folders.json" && !it.contains("metadata") }.forEach { (_, b) ->
                    val o = runCatching { JSONObject(b.decodeToString()) }.getOrNull() ?: return@forEach
                    if (o.has("pages") || o.has("name") || o.has("qrcode")) docs++
                }
            }
            val nImgs = entries.keys.count { it.contains("/") && (it.lowercase().endsWith(".jpg") || it.lowercase().endsWith(".png") || it.lowercase().endsWith(".webp")) }
            return BackupPreview("OSS Card Wallet backup", docs, nImgs, false, false)
        } else {
            val o = JSONObject(raw.decodeToString().trim().removePrefix("\ufeff"))
            val nCards = (o.optJSONArray("cards") ?: JSONArray()).length()
            return BackupPreview("Sleeve JSON backup", nCards, 0, encrypted, false)
        }
    }.getOrNull()

    /** Import Sleeve backup from bytes: encrypted wrapper, ZIP (with images), or plain JSON. */
    fun importBackupBytes(bytes: ByteArray, merge: Boolean = true, password: String = ""): ImportReport {
        importInProgress = true
        val report = try {
            runCatching { importBytesUnchecked(bytes, merge, password) }.getOrDefault(ImportReport())
        } finally {
            importInProgress = false
        }
        scheduleAutoBackup(delayMs = 0)
        return report
    }

    private fun importBytesUnchecked(bytes: ByteArray, merge: Boolean, password: String): ImportReport = runCatching {
        var raw = bytes
        val asText = runCatching { raw.decodeToString().trim().removePrefix("\ufeff") }.getOrNull()
        if (asText != null && isEncryptedBackup(asText)) {
            val candidates = buildList {
                if (password.isNotBlank()) add(password)
                add("sleeve-default-backup-key-v1")
            }
            val dec = candidates.firstNotNullOfOrNull { pass -> runCatching { decryptBackupToBytes(asText, pass) }.getOrNull() }
            if (dec != null) raw = dec
            else {
                if (password.isBlank()) return ImportReport(found = -1) // signals password needed
                return ImportReport() // wrong password
            }
        }
        val isZip = raw.size >= 2 && raw[0] == 'P'.code.toByte() && raw[1] == 'K'.code.toByte()
        if (isZip) {
            // Try Sleeve ZIP backup first (contains backup.json)
            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(raw.inputStream()).use { z -> generateSequence { z.nextEntry }.forEach { e -> if (!e.isDirectory) entries[e.name] = z.readBytes() } }
            val backupJson = entries["backup.json"] ?: entries["sleeve.json"]
            if (backupJson != null) {
                val before = cards.size
                load(JSONObject(backupJson.decodeToString().trim().removePrefix("\ufeff")), merge = merge)
                // restore images
                entries.filterKeys { it.startsWith("images/") }.forEach { (name, b) ->
                    val parts = name.removePrefix("images/").split("/", limit = 2)
                    if (parts.size == 2) {
                        val dir = File(ctx.filesDir, "cards/${parts[0]}").apply { mkdirs() }
                        runCatching { File(dir, parts[1]).writeBytes(b) }
                    }
                }
                save()
                val added = (cards.size - before).coerceAtLeast(0)
                return ImportReport(added = added, found = added)
            }
            // Not a Sleeve zip: try pkpass / OSS backup
            val pk = importPkPass(raw)
            if (pk != null) return ImportReport(added = 1, found = 1)
            return importOssBackup(raw, merge = merge)
        } else {
            val text = raw.decodeToString().trim().removePrefix("\ufeff")
            val ok = importJson(text, merge = merge, password = "")
            return if (ok) ImportReport(added = 1, found = 1) else ImportReport()
        }
    }.getOrDefault(ImportReport())

    /** Reads an Apple Wallet .pkpass (zip with pass.json). Returns the new card or null. */
    fun importPkPass(bytes: ByteArray): Card? = runCatching {
        var json: JSONObject? = null
        ZipInputStream(bytes.inputStream()).use { z ->
            generateSequence { z.nextEntry }.forEach { if (it.name == "pass.json") json = JSONObject(z.readBytes().decodeToString()) }
        }
        val p = json ?: return null
        val b = p.optJSONArray("barcodes")?.optJSONObject(0) ?: p.optJSONObject("barcode")
        val fmt = when (b?.optString("format")) {
            "PKBarcodeFormatPDF417" -> "PDF_417"; "PKBarcodeFormatAztec" -> "AZTEC"
            "PKBarcodeFormatCode128" -> "CODE_128"; else -> "QR_CODE"
        }
        val card = Card(
            title = p.optString("description", p.optString("organizationName", "Pass")),
            org = p.optString("organizationName"), type = "Ticket", style = 2,
            format = fmt, value = b?.optString("message").orEmpty(),
        )
        upsert(card); card
    }.getOrNull()

    data class ImportReport(val added: Int = 0, val updated: Int = 0, val skipped: Int = 0, val found: Int = 0)

    /** Imports cards from an OSS Card Wallet (OSS-DocumentScanner) backup zip. */
    fun importOssBackup(bytes: ByteArray, merge: Boolean = importMerge): ImportReport = runCatching {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { z ->
            generateSequence { z.nextEntry }.forEach { e -> if (!e.isDirectory) entries[e.name] = z.readBytes() }
        }
        // folders.json -> name map
        val folderNames = mutableMapOf<String, String>() // id string -> name
        entries["folders.json"]?.let { b ->
            runCatching {
                val arr = JSONArray(b.decodeToString())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.opt("id")?.toString().orEmpty(); val name = o.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) folderNames[id] = name
                }
            }
        }
        fun isImage(name: String): Boolean {
            val n = name.lowercase()
            return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")
        }
        fun importImagesFor(docId: String, cardId: String): List<String> {
            val prefix = "data/$docId/"
            val candidates = entries.filterKeys { (it.startsWith(prefix) || it.contains("/$docId/")) && isImage(it) }
                .toSortedMap()
            val dir = File(ctx.filesDir, "cards/$cardId").apply { mkdirs() }
            val out = mutableListOf<String>()
            candidates.values.forEachIndexed { idx, imgBytes ->
                val bmp = runCatching { android.graphics.BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size) }.getOrNull() ?: return@forEachIndexed
                val scaled = scaleBitmap(bmp, 1600)
                val name = "oss_${idx}.jpg"
                runCatching { FileOutputStream(File(dir, name)).use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
                out += name
            }
            return out
        }

        var added = 0; var updated = 0; var skipped = 0; var found = 0
        val handledIds = mutableSetOf<String>()
        fun handle(path: String, o: JSONObject) {
            val base = cardFromOssDoc(o, folderNames) ?: return
            found++
            if (!handledIds.add(base.id)) { skipped++; return }
            val exists = cards.any { it.id == base.id }
            if (exists && merge) { skipped++; return }
            val docId = o.optString("id").ifBlank { path.removeSuffix("/data.json").substringAfterLast('/').substringBeforeLast('/') .ifBlank { path.substringBeforeLast('/').substringAfterLast('/') } }
            val imgs = importImagesFor(docId, base.id)
            val card = if (imgs.isNotEmpty()) base.copy(images = (base.images + imgs).distinct()) else base
            upsert(card)
            if (exists) updated++ else added++
        }
        entries.filterKeys { it.endsWith("/data.json") || it == "data.json" }.forEach { (path, b) ->
            val o = runCatching { JSONObject(b.decodeToString()) }.getOrNull() ?: return@forEach
            handle(path, o)
        }
        if (found == 0) {
            entries.filterKeys { it.endsWith(".json") && it != "folders.json" && !it.contains("metadata") }.forEach { (path, b) ->
                val o = runCatching { JSONObject(b.decodeToString()) }.getOrNull() ?: return@forEach
                if (!o.has("pages") && !o.has("name") && !o.has("qrcode")) return@forEach
                handle(path, o)
            }
        }
        ImportReport(added = added, updated = updated, skipped = skipped, found = found)
    }.getOrDefault(ImportReport())

    private fun cardFromOssDoc(o: JSONObject, folderNames: Map<String, String>): Card? {
        val name = o.optString("name").ifBlank { o.optString("title") }
        val pages = o.optJSONArray("pages")
        // find first qrcode across pages
        var value = ""; var format = "QR_CODE"
        if (pages != null) {
            outer@ for (i in 0 until pages.length()) {
                val p = pages.optJSONObject(i) ?: continue
                val qrs = p.optJSONArray("qrcode") ?: continue
                for (j in 0 until qrs.length()) {
                    val q = qrs.optJSONObject(j) ?: continue
                    val text = q.optString("text").ifBlank { q.optString("value") }
                    if (text.isNotBlank()) { value = text; format = mapOssFormat(q.optString("format")); break@outer }
                }
            }
        }
        // also accept flat barcode fields
        if (value.isBlank()) {
            value = o.optString("barcodeValue").ifBlank { o.optString("qrcode") }
            if (value.isNotBlank()) format = mapOssFormat(o.optString("barcodeFormat").ifBlank { o.optString("format") })
        }
        val hasPages = (pages?.length() ?: 0) > 0
        if (name.isBlank() && value.isBlank() && !hasPages) return null
        val id = o.optString("id", UUID.randomUUID().toString())
        val extra = o.optJSONObject("extra")
        val org = extra?.optString("org").orEmpty().ifBlank { extra?.optString("organization").orEmpty() }
        val type = extra?.optString("type").orEmpty().ifBlank { "Other" }
        val notes = extra?.optString("notes").orEmpty()
        val expiry = extra?.optString("expiry").orEmpty()
        // map folder id to local folder (create by name if needed)
        val folderIds = o.optJSONArray("folders")
        var folderId = ""
        if (folderIds != null && folderIds.length() > 0) {
            val fid = folderIds.opt(0)?.toString().orEmpty()
            val fname = folderNames[fid]
            if (!fname.isNullOrBlank()) {
                val existing = folders.firstOrNull { it.name.equals(fname, true) }
                folderId = if (existing != null) existing.id else {
                    val nf = Folder(UUID.randomUUID().toString(), fname)
                    folders = folders + nf; nf.id
                }
            }
        }
        return Card(
            id = id, title = name.ifBlank { "Imported card" }, org = org,
            type = if (type in Card.TYPES) type else "Other",
            style = (kotlin.math.abs(id.hashCode()) % Stream.Ways.size),
            format = format, value = value, notes = notes, folderId = folderId,
            favourite = o.optBoolean("favourite", false), expiry = expiry,
            created = o.optLong("createdDate", o.optLong("created", System.currentTimeMillis())),
        )
    }

    private fun mapOssFormat(raw: String): String {
        val f = raw.trim().uppercase().replace('-', '_').replace(' ', '_')
        return when {
            f.isEmpty() -> "QR_CODE"
            f in setOf("QR_CODE", "QRCODE", "QR") -> "QR_CODE"
            f in setOf("CODE_128", "CODE128") -> "CODE_128"
            f in setOf("EAN_13", "EAN13") -> "EAN_13"
            f in setOf("EAN_8", "EAN8") -> "EAN_13" // closest we render; EAN-8 still decodes as EAN_8 name
            f in setOf("UPC_A", "UPCA") -> "UPC_A"
            f in setOf("UPC_E", "UPCE") -> "UPC_A"
            f in setOf("CODE_39", "CODE39") -> "CODE_39"
            f in setOf("PDF_417", "PDF417") -> "PDF_417"
            f in setOf("AZTEC") -> "AZTEC"
            f in setOf("DATA_MATRIX", "DATAMATRIX") -> "DATA_MATRIX"
            f in setOf("ITF") -> "CODE_128"
            f in setOf("CODABAR") -> "CODE_128"
            Card.FORMATS.any { it.first == f } -> f
            else -> "QR_CODE"
        }
    }
}
