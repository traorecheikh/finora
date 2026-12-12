package com.finora.app.core.ui

import androidx.compose.runtime.Composable

/** iOS Safari exposes no vibration API, so haptics are silent on the web. */
private object NoHaptics : FinoraHaptics {
    override fun tick() = Unit
    override fun confirm() = Unit
    override fun reject() = Unit
}

@Composable
actual fun rememberFinoraHaptics(): FinoraHaptics = NoHaptics
