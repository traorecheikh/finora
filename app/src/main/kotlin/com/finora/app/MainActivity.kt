package com.finora.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val rootViewModel: RootViewModel by viewModels()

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
            val isDarkMode by rootViewModel.isDarkMode.collectAsState()
            FinoraTheme(darkTheme = isDarkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RootScreen()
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
        "forecast" -> Screen.Forecast
        else -> null
    }

    companion object {
        const val EXTRA_DEEPLINK = "deeplink_destination"
    }
}
