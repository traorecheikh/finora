package com.finora.app

import android.os.Bundle
import android.content.Intent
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
import com.finora.app.ui.RootScreen
import com.finora.app.ui.RootViewModel
import com.finora.app.ui.theme.FinoraTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val rootViewModel: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        handleIntent(intent)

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
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val suggestionId = intent.getLongExtra("wave_suggestion_id", -1L)
        val openEdit = intent.getBooleanExtra("wave_open_edit", false)
        if (suggestionId != -1L && openEdit) {
            rootViewModel.onWaveEditTriggered(suggestionId)
        }

        when (intent.getStringExtra("deeplink_destination")) {
            "transactions" -> rootViewModel.onDeepLink(com.finora.app.ui.navigation.Screen.Transactions())
            "assistant"    -> rootViewModel.onDeepLink(com.finora.app.ui.navigation.Screen.Assistant())
            "forecast"     -> rootViewModel.onDeepLink(com.finora.app.ui.navigation.Screen.Forecast)
        }
    }
}
