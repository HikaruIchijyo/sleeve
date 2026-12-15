package dev.shadow.sleeve

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

private sealed interface Screen {
    data object Wallet : Screen
    data object Settings : Screen
    data class SettingsCat(val cat: String) : Screen
    data class Detail(val id: String) : Screen
    data class Editor(val id: String?) : Screen
}

class MainActivity : FragmentActivity() {
    companion object {
        const val ACTION_OPEN_CARD = "dev.shadow.sleeve.OPEN_CARD"
        const val EXTRA_CARD_ID = "card_id"
    }

    private lateinit var store: Store
    private var locked by mutableStateOf(false)
    private var lastPause = 0L
    private var pendingKeyguard: ((String?) -> Unit)? = null

    private val keyguardLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val cb = pendingKeyguard
        pendingKeyguard = null
        if (res.resultCode == android.app.Activity.RESULT_OK) cb?.invoke(null) else cb?.invoke("")
    }

    private fun readStream(intent: Intent?): Uri? {
        val i = intent ?: return null
        return when (i.action) {
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                list?.firstOrNull()
            }
            else -> null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(applicationContext)
        locked = store.lockEnabled
        // Open a .pkpass shared from another app.
        intent?.data?.takeIf { intent.action == Intent.ACTION_VIEW }?.let { uri ->
            runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { store.importPkPass(it) } }
        }
        val sharedImage = readStream(intent)
        val openCard = intent?.getStringExtra(EXTRA_CARD_ID)
        setContent {
            SleeveTheme(trueBlack = store.trueBlack) {
                var screen by remember {
                    mutableStateOf<Screen>(
                        when {
                            sharedImage != null -> Screen.Editor(null)
                            openCard != null && store.cards.any { it.id == openCard } -> Screen.Detail(openCard)
                            else -> Screen.Wallet
                        }
                    )
                }
                var seedImage by remember { mutableStateOf<Uri?>(sharedImage) }
                val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    ExpiryReminder.check(applicationContext, store.cards)
                }
                LaunchedEffect(store.hidePreviews) {
                    if (store.hidePreviews) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                LaunchedEffect(store.lockEnabled) { if (!store.lockEnabled) locked = false }
                BackHandler(screen != Screen.Wallet && !locked) {
                    screen = when (val s = screen) {
                        is Screen.Editor -> if (s.id != null) Screen.Detail(s.id) else Screen.Wallet
                        is Screen.SettingsCat -> Screen.Settings
                        else -> Screen.Wallet
                    }
                }
                if (store.lockEnabled && locked) {
                    Ground(trueBlack = store.trueBlack) {
                        LockScreen(store, onUnlock = { locked = false }, promptDevice = { cb -> promptDeviceUnlock(cb) })
                    }
                } else {
                    Ground(trueBlack = store.trueBlack) {
                        when (val s = screen) {
                            Screen.Wallet -> WalletScreen(store) { screen = Screen.Detail(it.id) }
                            Screen.Settings -> SettingsHomeScreen { screen = Screen.SettingsCat(it) }
                            is Screen.SettingsCat -> SettingsCategoryScreen(s.cat, store, onImported = { id -> if (id != null) screen = Screen.Detail(id) }, onBack = { screen = Screen.Settings })
                            is Screen.Detail -> store.cards.firstOrNull { it.id == s.id }
                                ?.let { c -> DetailScreen(c, store, { screen = Screen.Wallet }) { screen = Screen.Editor(c.id) } }
                                ?: LaunchedEffect(s) { screen = Screen.Wallet }
                            is Screen.Editor -> EditorScreen(
                                initial = s.id?.let { id -> store.cards.firstOrNull { it.id == id } },
                                store = store,
                                initialImage = seedImage,
                                onClose = {
                                    val wasNew = s.id == null
                                    seedImage = null
                                    screen = if (!wasNew) Screen.Detail(s.id!!) else Screen.Wallet
                                },
                            )
                        }
                        if (screen == Screen.Wallet || screen == Screen.Settings) {
                            Box(Modifier.navigationBarsPadding().align(Alignment.BottomCenter)) {
                                Dock({ screen = Screen.Wallet }, { screen = Screen.Editor(null) }, { screen = Screen.Settings }, if (screen == Screen.Wallet) "wallet" else "settings")
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::store.isInitialized || !store.lockEnabled || lastPause == 0L) return
        val minutes = store.autoLockMinutes
        val elapsed = System.currentTimeMillis() - lastPause
        val shouldLock = minutes <= 0 || elapsed >= minutes * 60_000L
        if (shouldLock) locked = true
    }

    override fun onPause() {
        super.onPause()
        if (::store.isInitialized && store.lockEnabled) lastPause = System.currentTimeMillis()
        if (::store.isInitialized) store.flushBackup()
        runCatching { SleeveWidget.refresh(applicationContext) }
    }

    /**
     * Fingerprint/face or the device screen lock. API 30+ shows both in one prompt; older versions
     * show biometrics and fall back to the keyguard PIN/pattern.
     */
    private fun promptDeviceUnlock(onResult: (String?) -> Unit) {
        val combined = Build.VERSION.SDK_INT >= 30
        val authenticators = if (combined) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }
        val status = runCatching { BiometricManager.from(this).canAuthenticate(authenticators) }
            .getOrDefault(BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED)
        if (status != BiometricManager.BIOMETRIC_SUCCESS) {
            if (combined) onResult("Set a fingerprint, face or screen lock in Android settings first.")
            else keyguardUnlock(onResult)
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(null)
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val fallback = !combined && (
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS ||
                            errorCode == BiometricPrompt.ERROR_HW_NOT_PRESENT ||
                            errorCode == BiometricPrompt.ERROR_HW_UNAVAILABLE
                        )
                    when {
                        fallback -> keyguardUnlock(onResult)
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.ERROR_CANCELED -> onResult("")
                        else -> onResult(errString.toString())
                    }
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Sleeve")
            .setAllowedAuthenticators(authenticators)
            .apply {
                if (combined) setSubtitle("Confirm it's you")
                else setNegativeButtonText("Use screen lock PIN")
            }
            .build()
        runCatching { prompt.authenticate(info) }.onFailure { keyguardUnlock(onResult) }
    }

    private fun keyguardUnlock(onResult: (String?) -> Unit) {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isDeviceSecure) {
            onResult("Set a screen lock in Android settings first.")
            return
        }
        val intent = runCatching {
            km.createConfirmDeviceCredentialIntent("Unlock Sleeve", "Confirm it's you")
        }.getOrNull()
        if (intent == null) {
            onResult("Device lock unavailable.")
            return
        }
        pendingKeyguard = onResult
        runCatching { keyguardLauncher.launch(intent) }.onFailure {
            pendingKeyguard = null
            onResult("Device lock unavailable.")
        }
    }
}

@Composable
private fun LockScreen(store: Store, onUnlock: () -> Unit, promptDevice: ((String?) -> Unit) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    val method = store.effectiveUnlockMethod()
    // Device-only mode still offers the PIN when one exists, so a removed screen lock can't lock you out.
    var pinMode by remember { mutableStateOf(method != "device") }

    fun deviceUnlock() {
        err = ""
        promptDevice { problem ->
            when {
                problem == null -> onUnlock()
                problem.isNotBlank() -> err = problem
            }
        }
    }

    LaunchedEffect(Unit) {
        if (method != "pin") deviceUnlock()
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Sleeve is locked", style = MaterialTheme.typography.titleLarge, color = Stream.Text)
        Spacer(Modifier.height(6.dp))
        Text(
            when (method) {
                "pin" -> "Enter your PIN to open your passes."
                "both" -> "Use your device lock or your Sleeve PIN."
                else -> "Unlock with your fingerprint, face or screen lock."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Stream.Muted,
        )
        Spacer(Modifier.height(22.dp))
        if (pinMode) {
            GlassField("PIN", pin, { pin = it.filter { ch -> ch.isDigit() }.take(12) }, keyboard = KeyboardType.NumberPassword)
            Spacer(Modifier.height(10.dp))
            if (err.isNotBlank()) Text(err, style = MaterialTheme.typography.bodySmall, color = Stream.Coral)
            Spacer(Modifier.height(10.dp))
            Pill("Unlock with PIN", true, Modifier.fillMaxWidth()) {
                if (store.verifyPin(pin)) onUnlock() else { err = "Wrong PIN, try again."; pin = "" }
            }
            Spacer(Modifier.height(8.dp))
        } else if (err.isNotBlank()) {
            Text(err, style = MaterialTheme.typography.bodySmall, color = Stream.Coral)
            Spacer(Modifier.height(10.dp))
        }
        if (method == "device" && !pinMode && store.hasPin()) {
            Pill("Use Sleeve PIN", false, Modifier.fillMaxWidth()) { err = ""; pinMode = true }
        } else {
            Pill(
                if (method == "pin") "Use device lock" else "Unlock with device",
                method == "device",
                Modifier.fillMaxWidth(),
            ) { if (method == "pin") pinMode = false; deviceUnlock() }
        }
    }
}
