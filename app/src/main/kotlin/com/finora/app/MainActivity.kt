package com.finora.app

import org.koin.androidx.viewmodel.ext.android.viewModel
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.finora.app.features.wave.WaveActionReceiver
import com.finora.app.ui.AppLockState
import com.finora.app.ui.RootScreen
import com.finora.app.ui.RootViewModel
import com.finora.app.ui.navigation.Screen
import com.finora.app.ui.theme.FinoraTheme
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val rootViewModel: RootViewModel by viewModel()

    /**
     * Finora is French only: run the Activity in French whatever the phone's language, so the
     * Material pieces it draws (date picker "Sélectionner une date", weekday initials, month names,
     * TalkBack hints) match the rest of the app instead of appearing in English.
     */
    override fun attachBaseContext(newBase: android.content.Context) {
        val config = android.content.res.Configuration(newBase.resources.configuration)
        config.setLocale(java.util.Locale.FRANCE)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the splash until the lock decision is known, so no balance flashes before the lock.
        splash.setKeepOnScreenCondition { rootViewModel.lockState.value == AppLockState.Unknown }

        // Hide balances from Recents/screenshots whenever the app lock is enabled.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                rootViewModel.secureWindow.collect { secure ->
                    if (secure) {
                        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        }

        // On recreation (rotation, process restore) the launch intent was already handled.
        if (savedInstanceState == null) {
            handleIntent(intent)
        }

        enableEdgeToEdge()
        setContent {
            val themeMode by rootViewModel.themeMode.collectAsState()
            val isDarkMode = when (themeMode) {
                com.finora.app.data.local.datastore.THEME_DARK -> true
                com.finora.app.data.local.datastore.THEME_LIGHT -> false
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            FinoraTheme(darkTheme = isDarkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.finora.app.core.platform.LocalPlatformUi provides com.finora.app.platform.AndroidPlatformUi
                    ) {
                        RootScreen()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /**
     * MainActivity is exported, so extras are untrusted: only known deeplink targets and
     * existing pending Wave suggestion ids are accepted. Extras are consumed once.
     */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val suggestionId = runCatching {
            intent.getLongExtra(WaveActionReceiver.EXTRA_SUGGESTION_ID, -1L)
        }.getOrDefault(-1L)
        val openEdit = runCatching {
            intent.getBooleanExtra(WaveActionReceiver.EXTRA_OPEN_EDIT, false)
        }.getOrDefault(false)
        if (openEdit && suggestionId > 0L) {
            // Opened from the notification: it has done its job, take it away.
            getSystemService(android.app.NotificationManager::class.java)
                ?.cancel(com.finora.app.features.wave.WaveListenerService.NOTIF_TAG, suggestionId.toInt())
            rootViewModel.onWaveEditTriggered(suggestionId)
        }

        val destination = runCatching { intent.getStringExtra(EXTRA_DEEPLINK) }.getOrNull()
        deeplinkFor(destination)?.let(rootViewModel::onDeepLink)

        intent.removeExtra(WaveActionReceiver.EXTRA_SUGGESTION_ID)
        intent.removeExtra(WaveActionReceiver.EXTRA_OPEN_EDIT)
        intent.removeExtra(EXTRA_DEEPLINK)
    }

    private fun deeplinkFor(destination: String?): Screen? = when (destination) {
        "transactions" -> Screen.Transactions()
        "assistant" -> Screen.Assistant()
        "forecast" -> Screen.Bilan
        "budgets" -> Screen.Budgets
        else -> null
    }

    companion object {
        const val EXTRA_DEEPLINK = "deeplink_destination"
    }
}
