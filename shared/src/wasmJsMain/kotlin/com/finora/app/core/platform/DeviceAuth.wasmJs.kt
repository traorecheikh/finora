package com.finora.app.core.platform

import androidx.compose.runtime.Composable

/** The web has no device lock to ask for (the app lock is never enabled there). */
@Composable
actual fun rememberDeviceAuthenticator(
    title: String,
    unavailableMessage: String,
    onAuthenticated: () -> Unit,
    onError: (String?) -> Unit,
): () -> Unit = { onAuthenticated() }
