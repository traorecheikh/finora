package com.finora.app.core.platform

import androidx.compose.foundation.layout.isImeVisible as imeVisibleInsets
import androidx.compose.runtime.Composable

internal actual val platformIsAndroid: Boolean = true

internal actual fun platformLog(level: String, tag: String, msg: String, tr: Throwable?) {
    when (level) {
        "D" -> android.util.Log.d(tag, msg, tr)
        "I" -> android.util.Log.i(tag, msg, tr)
        "W" -> android.util.Log.w(tag, msg, tr)
        else -> android.util.Log.e(tag, msg, tr)
    }
}

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) =
    androidx.activity.compose.BackHandler(enabled, onBack)

actual fun Throwable.isUniqueConstraintViolation(): Boolean =
    this is android.database.sqlite.SQLiteConstraintException || this is UniqueConstraintException

actual val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.IO

@Composable
actual fun SystemBarsEffect(darkTheme: Boolean, background: androidx.compose.ui.graphics.Color) {
    val view = androidx.compose.ui.platform.LocalView.current
    if (view.isInEditMode) return
    androidx.compose.runtime.SideEffect {
        val window = (view.context as android.app.Activity).window
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        val insets = androidx.core.view.WindowCompat.getInsetsController(window, view)
        insets.isAppearanceLightStatusBars = !darkTheme
        insets.isAppearanceLightNavigationBars = !darkTheme
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
actual fun isImeVisible(): Boolean = androidx.compose.foundation.layout.WindowInsets.Companion.isImeVisibleCompat()

/** Wave listener helpers live in :app (they need the service class); it registers them here. */
object AndroidWaveListener {
    var isEnabled: (android.content.Context) -> Boolean = { false }
    var openSettings: (android.content.Context) -> Unit = {}
}

@Composable
actual fun rememberWaveListenerControl(): WaveListenerControl {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(context) {
        object : WaveListenerControl {
            override val isSupported = true
            override fun isEnabled() = AndroidWaveListener.isEnabled(context)
            override fun openSettings() = AndroidWaveListener.openSettings(context)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.WindowInsets.Companion.isImeVisibleCompat(): Boolean = imeVisibleInsets
