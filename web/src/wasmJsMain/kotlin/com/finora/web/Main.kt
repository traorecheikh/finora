package com.finora.web

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeViewport
import com.finora.app.core.platform.BuildInfo
import com.finora.app.core.platform.LocalPlatformUi
import com.finora.app.core.platform.PlatformUi
import com.finora.app.core.platform.SettingsNavigation
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.data.local.datastore.THEME_DARK
import com.finora.app.data.local.datastore.THEME_LIGHT
import com.finora.app.data.local.datastore.THEME_SYSTEM
import com.finora.app.ui.RootScreen
import com.finora.app.ui.theme.FinoraTheme
import com.finora.web.di.webModule
import com.finora.web.platform.requestPersistentStorage
import com.finora.web.settings.WebSettingsScreen
import kotlinx.browser.document
import org.koin.compose.koinInject
import org.koin.core.context.startKoin

private object WebPlatformUi : PlatformUi {
    @Composable override fun UpdatePrompt() = Unit // the service worker updates the app itself

    @Composable override fun SettingsScreen(navigation: SettingsNavigation) = WebSettingsScreen(navigation)
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    BuildInfo.versionName = "web"
    startKoin { modules(webModule) }
    requestPersistentStorage()
    ComposeViewport(document.body!!) {
        androidx.compose.runtime.LaunchedEffect(Unit) { document.getElementById("splash")?.remove() }
        val prefs = koinInject<PreferenceManager>()
        val themeMode by prefs.themeMode.collectAsState(THEME_SYSTEM)
        val dark = when (themeMode) {
            THEME_DARK -> true
            THEME_LIGHT -> false
            else -> isSystemInDarkTheme()
        }
        FinoraTheme(darkTheme = dark) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                CompositionLocalProvider(LocalPlatformUi provides WebPlatformUi) {
                    RootScreen()
                }
            }
        }
    }
}
