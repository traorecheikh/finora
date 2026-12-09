package com.finora.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.finora.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** A GitHub release newer than the installed app. */
data class AppRelease(
    val version: String,
    val notes: String,
    val apkUrl: String,
    /** Hex SHA-256 published by GitHub for the APK, when available. */
    val sha256: String?,
    val sizeBytes: Long,
)

/**
 * Updates from GitHub Releases (public repo [REPO]): the latest release's tag (vX.Y.Z) is compared
 * with [BuildConfig.VERSION_NAME]; its .apk asset is downloaded, checked against GitHub's SHA-256
 * digest and handed to the system installer. Android itself refuses an APK signed with another
 * key, so only builds signed with the Finora release key can replace the app.
 */
@Singleton
class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Newest release if it is newer than this build, null otherwise. Network errors -> failure. */
    suspend fun check(): Result<AppRelease?> = withContext(Dispatchers.IO) {
        runCatching {
            val json = get(LATEST_URL)
            parseLatest(json, BuildConfig.VERSION_NAME)
        }
    }

    /** Downloads [release] into the cache and verifies it. [onProgress] gets 0..1. */
    suspend fun download(release: AppRelease, onProgress: (Float) -> Unit = {}): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val target = File(dir, "finora-${release.version}.apk")
            val digest = MessageDigest.getInstance("SHA-256")
            val conn = open(release.apkUrl)
            try {
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
                conn.inputStream.use { input ->
                    target.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            read += n
                            if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (release.sha256 != null && !release.sha256.equals(actual, ignoreCase = true)) {
                target.delete()
                error("Fichier corrompu")
            }
            target
        }
    }

    /** True when Android lets Finora open the installer (Settings > install unknown apps). */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the screen where the user allows Finora to install updates. */
    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "Finora-Android")
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            error("HTTP ${conn.responseCode}")
        }
        return conn
    }

    private fun get(url: String): String {
        val conn = open(url)
        return try { conn.inputStream.bufferedReader().use { it.readText() } } finally { conn.disconnect() }
    }

    companion object {
        const val REPO = "traorecheikh/finora"
        private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"

        /** Parses GitHub's "latest release" JSON; null when it is not newer than [currentVersion]. */
        fun parseLatest(json: String, currentVersion: String): AppRelease? {
            val o = Json.parseToJsonElement(json).jsonObject
            fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull
            fun JsonObject.bool(k: String) = this[k]?.jsonPrimitive?.booleanOrNull == true
            if (o.bool("draft") || o.bool("prerelease")) return null
            val version = o.str("tag_name")?.removePrefix("v") ?: return null
            if (compareVersions(version, currentVersion) <= 0) return null
            for (element in o["assets"]?.jsonArray.orEmpty()) {
                val a = element.jsonObject
                if (a.str("name")?.endsWith(".apk") != true) continue
                val url = a.str("browser_download_url") ?: continue
                // Only download over HTTPS from this repository's releases.
                if (!url.startsWith("https://github.com/$REPO/releases/download/")) continue
                return AppRelease(
                    version = version,
                    notes = o.str("body").orEmpty().trim(),
                    apkUrl = url,
                    sha256 = a.str("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
                    sizeBytes = a["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                )
            }
            return null
        }

        /** "1.10.0" > "1.9.3"; missing parts count as 0; a suffix ("-beta") is ignored. */
        fun compareVersions(a: String, b: String): Int {
            fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val x = parts(a)
            val y = parts(b)
            for (i in 0 until maxOf(x.size, y.size)) {
                val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
                if (c != 0) return c
            }
            return 0
        }
    }
}
