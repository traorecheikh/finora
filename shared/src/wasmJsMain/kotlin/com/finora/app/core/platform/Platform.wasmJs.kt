package com.finora.app.core.platform

import androidx.compose.runtime.Composable

internal actual val platformIsAndroid: Boolean = false

private fun consoleLog(line: String): Unit = js("console.log(line)")

internal actual fun platformLog(level: String, tag: String, msg: String, tr: Throwable?) {
    if (level == "D" && !BuildInfo.isDebug) return
    consoleLog("$level/$tag: $msg" + (tr?.let { " — ${it.message}" } ?: ""))
}

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

actual fun Throwable.isUniqueConstraintViolation(): Boolean = this is UniqueConstraintException

actual val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.Default

private fun setThemeColor(color: String): Unit =
    js("{ var m = document.querySelector('meta[name=theme-color]'); if (m) m.setAttribute('content', color); document.documentElement.style.background = color; document.body.style.background = color; }")

@Composable
actual fun SystemBarsEffect(darkTheme: Boolean, background: androidx.compose.ui.graphics.Color) {
    val argb = background.value.toLong() ushr 32
    val hex = "#" + (argb and 0xFFFFFF).toString(16).padStart(6, '0')
    androidx.compose.runtime.SideEffect { setThemeColor(hex) }
}

@Composable
actual fun isImeVisible(): Boolean = false

@Composable
actual fun rememberWaveListenerControl(): WaveListenerControl = NoWaveListener

private object NoWaveListener : WaveListenerControl {
    override val isSupported = false
    override fun isEnabled() = false
    override fun openSettings() = Unit
}
