package dev.shadow.sleeve

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

private sealed interface Screen {
    data object Wallet : Screen
    data object Settings : Screen
    data class SettingsCat(val cat: String) : Screen
    data class Detail(val id: String) : Screen
    data class Editor(val id: String?) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(applicationContext)
        // Open a .pkpass shared from another app.
        intent?.data?.takeIf { intent.action == android.content.Intent.ACTION_VIEW }?.let { uri ->
            runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { store.importPkPass(it) } }
        }
        setContent {
            SleeveTheme(trueBlack = store.trueBlack) {
                var screen by remember { mutableStateOf<Screen>(Screen.Wallet) }
                val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
                LaunchedEffect(Unit) {
                    if (android.os.Build.VERSION.SDK_INT >= 33) notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    ExpiryReminder.check(applicationContext, store.cards)
                }
                LaunchedEffect(store.hidePreviews) {
                    if (store.hidePreviews) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                BackHandler(screen != Screen.Wallet) {
                    screen = when (val s = screen) {
                        is Screen.Editor -> if (s.id != null) Screen.Detail(s.id) else Screen.Wallet
                        is Screen.SettingsCat -> Screen.Settings
                        else -> Screen.Wallet
                    }
                }
                Ground(trueBlack = store.trueBlack) {
                    when (val s = screen) {
                        Screen.Wallet -> WalletScreen(store) { screen = Screen.Detail(it.id) }
                        Screen.Settings -> SettingsHomeScreen { screen = Screen.SettingsCat(it) }
                        is Screen.SettingsCat -> SettingsCategoryScreen(s.cat, store, onImported = { id -> if (id != null) screen = Screen.Detail(id) }, onBack = { screen = Screen.Settings })
                        is Screen.Detail -> store.cards.firstOrNull { it.id == s.id }
                            ?.let { c -> DetailScreen(c, store, { screen = Screen.Wallet }) { screen = Screen.Editor(c.id) } }
                            ?: LaunchedEffect(s) { screen = Screen.Wallet }
                        is Screen.Editor -> EditorScreen(s.id?.let { id -> store.cards.firstOrNull { it.id == id } }, store) {
                            screen = if (s.id != null) Screen.Detail(s.id) else Screen.Wallet
                        }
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
