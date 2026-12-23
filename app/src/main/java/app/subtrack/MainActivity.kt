package app.subtrack

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import app.subtrack.detection.ShareIntentHandler
import app.subtrack.domain.model.AppSettings
import app.subtrack.domain.model.ThemeMode
import app.subtrack.ui.navigation.AddTransactionRoute
import app.subtrack.ui.navigation.AppNavHost
import app.subtrack.ui.navigation.DetailRoute
import app.subtrack.ui.navigation.DetectedRoute
import app.subtrack.ui.navigation.EditRoute
import app.subtrack.ui.navigation.SpendingRoute
import app.subtrack.ui.navigation.TransactionRoute
import app.subtrack.ui.theme.SubTrackTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val settingsState = MutableStateFlow<AppSettings?>(null)
    private var pendingRoute by mutableStateOf<Any?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { settingsState.value == null }
        enableEdgeToEdge()

        val settingsRepo = appContainer.settingsRepository
        lifecycleScope.launch { settingsRepo.settings.collect { settingsState.value = it } }
        if (savedInstanceState == null) handleIntent(intent)

        setContent {
            val settings by settingsState.collectAsState()
            val current = settings
            if (current != null) {
                val startOnboarding = remember { !current.onboardingDone }
                val systemDark = isSystemInDarkTheme()
                val dark = when (current.themeMode) {
                    ThemeMode.SYSTEM -> systemDark
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                DisposableEffect(dark) {
                    val style = if (dark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                    onDispose {}
                }
                val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
                LaunchedEffect(current.onboardingDone) {
                    if (current.onboardingDone && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                SubTrackTheme(themeMode = current.themeMode, dynamicColor = current.dynamicColor) {
                    AppNavHost(
                        startOnboarding = startOnboarding,
                        pendingRoute = pendingRoute,
                        onPendingConsumed = { pendingRoute = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when {
            intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true -> {
                lifecycleScope.launch {
                    val id = ShareIntentHandler.handle(applicationContext, intent)
                    if (id != null) pendingRoute = EditRoute(detectedId = id)
                }
            }
            intent.getLongExtra(EXTRA_SUBSCRIPTION_ID, 0L) > 0L ->
                pendingRoute = DetailRoute(intent.getLongExtra(EXTRA_SUBSCRIPTION_ID, 0L))
            intent.getLongExtra(EXTRA_TRANSACTION_ID, 0L) > 0L ->
                pendingRoute = TransactionRoute(intent.getLongExtra(EXTRA_TRANSACTION_ID, 0L))
            intent.getStringExtra(EXTRA_ADD_TX_TYPE) != null ->
                pendingRoute = AddTransactionRoute(if (intent.getStringExtra(EXTRA_ADD_TX_TYPE) == "INCOME") "INCOME" else "EXPENSE")
            intent.getBooleanExtra(EXTRA_OPEN_SPENDING, false) -> pendingRoute = SpendingRoute
            intent.getBooleanExtra(EXTRA_OPEN_ADD, false) -> pendingRoute = EditRoute()
            intent.getBooleanExtra(EXTRA_OPEN_DETECTED, false) -> pendingRoute = DetectedRoute
        }
    }

    companion object {
        const val EXTRA_SUBSCRIPTION_ID = "app.subtrack.extra.SUBSCRIPTION_ID"
        const val EXTRA_OPEN_ADD = "app.subtrack.extra.OPEN_ADD"
        const val EXTRA_OPEN_DETECTED = "app.subtrack.extra.OPEN_DETECTED"
        const val EXTRA_OPEN_SPENDING = "app.subtrack.extra.OPEN_SPENDING"
        const val EXTRA_TRANSACTION_ID = "app.subtrack.extra.TRANSACTION_ID"
        const val EXTRA_ADD_TX_TYPE = "app.subtrack.extra.ADD_TX_TYPE"
    }
}
