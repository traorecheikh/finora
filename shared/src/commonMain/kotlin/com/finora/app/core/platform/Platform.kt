package com.finora.app.core.platform

import androidx.compose.runtime.Composable

/** Build facts the shared code needs; filled in by each app at startup. */
object BuildInfo {
    var isDebug: Boolean = false
    var versionName: String = "web"
    /** False on the web PWA: no notifications, Wave listener, biometrics or APK updates. */
    val isAndroid: Boolean get() = platformIsAndroid
}

internal expect val platformIsAndroid: Boolean

/** android.util.Log stand-in. */
object Log {
    fun d(tag: String, msg: String, tr: Throwable? = null) = platformLog("D", tag, msg, tr)
    fun i(tag: String, msg: String, tr: Throwable? = null) = platformLog("I", tag, msg, tr)
    fun w(tag: String, msg: String, tr: Throwable? = null) = platformLog("W", tag, msg, tr)
    fun w(tag: String, tr: Throwable) = platformLog("W", tag, "", tr)
    fun e(tag: String, msg: String, tr: Throwable? = null) = platformLog("E", tag, msg, tr)
}

internal expect fun platformLog(level: String, tag: String, msg: String, tr: Throwable?)

/** System back (Android back gesture; a no-op on the web, where the browser handles history). */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** Thrown by non-SQLite stores when a unique index would be broken. */
class UniqueConstraintException(message: String) : IllegalStateException(message)

/** True for a unique-index violation (SQLiteConstraintException on Android). */
expect fun Throwable.isUniqueConstraintViolation(): Boolean

/** Status/navigation bar appearance (Android window; the web's theme-color meta tag). */
@Composable
expect fun SystemBarsEffect(darkTheme: Boolean, background: androidx.compose.ui.graphics.Color)

/** Whether the on-screen keyboard is showing. */
@Composable
expect fun isImeVisible(): Boolean

/** Wave notification listener (Android only). */
interface WaveListenerControl {
    val isSupported: Boolean
    fun isEnabled(): Boolean
    fun openSettings()
}

@Composable
expect fun rememberWaveListenerControl(): WaveListenerControl
