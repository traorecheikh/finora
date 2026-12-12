package com.finora.app.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** Where the Settings screen can lead. */
class SettingsNavigation(
    val onNavigateBack: () -> Unit,
    val onNavigateToBudgets: () -> Unit,
    val onNavigateToRecurringRules: () -> Unit,
    val onNavigateToCategories: () -> Unit,
    val onNavigateToWaveInbox: () -> Unit,
)

/** Screens and overlays that differ per platform; each app provides one at its root. */
interface PlatformUi {
    /** Offers an app update when one is published (Android APK updates; nothing on the web). */
    @Composable
    fun UpdatePrompt()

    @Composable
    fun SettingsScreen(navigation: SettingsNavigation)
}

val LocalPlatformUi = staticCompositionLocalOf<PlatformUi> { error("PlatformUi not provided") }

/**
 * Returns a function that asks the user to unlock (biometrics or device credential on Android).
 * [onError] receives a message to show, or null when the user simply cancelled.
 */
@Composable
expect fun rememberDeviceAuthenticator(
    title: String,
    unavailableMessage: String,
    onAuthenticated: () -> Unit,
    onError: (String?) -> Unit,
): () -> Unit
