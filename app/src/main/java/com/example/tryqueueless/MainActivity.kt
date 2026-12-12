package com.example.tryqueueless

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.example.tryqueueless.ui.theme.QueueLessTheme
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {

    private lateinit var store: A11yStore
    private lateinit var alerts: AlertManager

    // Android 13+ asks the user before an app may show notifications.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* app works either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = A11yStore(this)
        alerts = AlertManager(this)
        OrderNotifier.ensureChannel(this)
        applySystemBars(isDarkTheme(store.settings.theme))
        askNotificationPermission()

        setContent {
            val settings = store.settings
            val dark = isDarkTheme(settings.theme)

            // Status bar icons follow the chosen theme (light icons on dark themes).
            LaunchedEffect(dark) { applySystemBars(dark) }
            LaunchedEffect(settings.speechRate) { alerts.speechRate = settings.speechRate }

            CompositionLocalProvider(
                LocalA11y provides settings,
                LocalAlerts provides alerts
            ) {
                QueueLessTheme(settings) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        QueueLessApp(store)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        alerts.shutdown()
        super.onDestroy()
    }

    private fun isDarkTheme(theme: AppTheme) = theme == AppTheme.DARK || theme == AppTheme.HIGH_CONTRAST

    private fun applySystemBars(dark: Boolean) {
        val transparent = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private enum class AppScreen { LOGIN, REGISTER, ACCESSIBILITY, HOME }

/**
 * App flow:
 *   first launch -> "How can we make ordering easier?" (access profiles)
 *   -> Log in / Order as guest / Register -> Home (menu, order, accessibility, profile)
 */
@Composable
fun QueueLessApp(store: A11yStore) {
    val auth = remember { FirebaseAuth.getInstance() }
    var screen by rememberSaveable {
        mutableStateOf(if (auth.currentUser != null) AppScreen.HOME else AppScreen.LOGIN)
    }

    if (!store.settings.onboardingDone) {
        OnboardingScreen(store = store, onDone = { store.update { it.copy(onboardingDone = true) } })
        return
    }

    BackHandler(enabled = screen == AppScreen.REGISTER || screen == AppScreen.ACCESSIBILITY) {
        screen = AppScreen.LOGIN
    }

    when (screen) {
        AppScreen.LOGIN -> LoginScreen(
            onLoginSuccess = { screen = AppScreen.HOME },
            onNavigateToRegister = { screen = AppScreen.REGISTER },
            onOpenAccessibility = { screen = AppScreen.ACCESSIBILITY }
        )
        AppScreen.REGISTER -> RegisterScreen(
            onRegisterSuccess = { screen = AppScreen.HOME },
            onNavigateToLogin = { screen = AppScreen.LOGIN }
        )
        AppScreen.ACCESSIBILITY -> PreLoginAccessibilityScreen(store = store, onBack = { screen = AppScreen.LOGIN })
        AppScreen.HOME -> {
            // A new key per account, so nothing from the last user (cart, ticket) is left over.
            key(auth.currentUser?.uid) {
                MainScaffoldScreen(
                    store = store,
                    onLogout = {
                        auth.signOut()
                        screen = AppScreen.LOGIN
                    }
                )
            }
        }
    }
}

/** Accessibility settings reachable from the login screen, before signing in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreLoginAccessibilityScreen(store: A11yStore, onBack: () -> Unit) {
    val a11y = LocalA11y.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CappedFontScale(1.3f) {
                TopAppBar(
                    title = { Text(APP_NAME, color = MaterialTheme.colorScheme.primary) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.size(a11y.minTouch)) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back to log in")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            }
        }
    ) { inner ->
        Box(Modifier.padding(inner)) {
            AccessibilitySettingsHost(store)
        }
    }
}
