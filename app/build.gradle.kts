import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// ---------------------------------------------------------------------------
// Secrets come from local.properties (never committed) or environment variables.
// ---------------------------------------------------------------------------
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun secret(name: String): String? =
    (localProps.getProperty(name) ?: providers.environmentVariable(name).orNull)
        ?.trim()?.takeIf { it.isNotEmpty() }

// App version: one file, bumped by scripts/release.sh (in-app updates compare VERSION_NAME).
val versionProps = Properties().apply {
    val f = rootProject.file("version.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

val releaseStoreFile: File = file(secret("FINORA_KEYSTORE_FILE") ?: "finora-release.jks")
val releaseStorePassword: String? = secret("FINORA_KEYSTORE_PASSWORD")
val releaseKeyAlias: String = secret("FINORA_KEY_ALIAS") ?: "finora"
val releaseKeyPassword: String? = secret("FINORA_KEY_PASSWORD") ?: releaseStorePassword
val hasReleaseSigning: Boolean = releaseStorePassword != null && releaseStoreFile.exists()

val debugStoreFile: File = File(
    secret("FINORA_DEBUG_KEYSTORE")
        ?: ((providers.environmentVariable("ANDROID_USER_HOME").orNull
            ?: (System.getProperty("user.home") + "/.android")) + "/debug.keystore")
)

/** SHA-256 of the DER-encoded signing certificate, or null if the keystore is unavailable. */
fun signingCertSha256(store: File, storePassword: String?, alias: String): ByteArray? {
    if (!store.exists() || storePassword == null) return null
    return try {
        val ks = KeyStore.getInstance(store, storePassword.toCharArray())
        val cert = ks.getCertificate(alias) ?: return null
        MessageDigest.getInstance("SHA-256").digest(cert.encoded)
    } catch (e: Exception) {
        logger.warn("Finora: cannot read signing certificate from ${store.name}: ${e.javaClass.simpleName}")
        null
    }
}

fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int = 32): ByteArray {
    val extract = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(salt, "HmacSHA256")) }
    val prk = extract.doFinal(ikm)
    val expand = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(prk, "HmacSHA256")) }
    val out = ByteArrayOutputStream()
    var previous = ByteArray(0)
    var counter = 1
    while (out.size() < length) {
        expand.update(previous)
        expand.update(info)
        expand.update(counter.toByte())
        previous = expand.doFinal()
        out.write(previous)
        counter++
    }
    return out.toByteArray().copyOf(length)
}

/**
 * Encrypts the Gemini API key so it only decrypts inside an APK signed with [certSha256]:
 *  1. AES-256-GCM with a key derived by HKDF-SHA256(ikm = signing cert SHA-256,
 *     salt = random per build, info = applicationId); AAD = applicationId.
 *  2. The IV+ciphertext+tag blob is XOR-masked with a random pad and split into
 *     several BuildConfig fields (KV_P1..KV_P3, KV_PAD, KV_SALT).
 *  3. R8 obfuscates the runtime reader (core/security/KeyVault.kt).
 * Returns the field values, all empty when the key or certificate is missing.
 */
fun keyVaultFields(apiKey: String?, certSha256: ByteArray?, applicationId: String): Map<String, String> {
    val names = listOf("KV_P1", "KV_P2", "KV_P3", "KV_PAD", "KV_SALT")
    if (apiKey.isNullOrEmpty() || certSha256 == null) return names.associateWith { "" }
    val rng = SecureRandom()
    val salt = ByteArray(32).also { rng.nextBytes(it) }
    val aesKey = hkdfSha256(certSha256, salt, applicationId.toByteArray(Charsets.UTF_8))
    val iv = ByteArray(12).also { rng.nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, iv))
        updateAAD(applicationId.toByteArray(Charsets.UTF_8))
    }
    val blob = iv + cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
    val pad = ByteArray(blob.size).also { rng.nextBytes(it) }
    val masked = ByteArray(blob.size) { i -> (blob[i].toInt() xor pad[i].toInt()).toByte() }
    val third = (masked.size + 2) / 3
    val b64 = Base64.getEncoder()
    return mapOf(
        "KV_P1" to b64.encodeToString(masked.copyOfRange(0, third)),
        "KV_P2" to b64.encodeToString(masked.copyOfRange(third, minOf(2 * third, masked.size))),
        "KV_P3" to b64.encodeToString(masked.copyOfRange(minOf(2 * third, masked.size), masked.size)),
        "KV_PAD" to b64.encodeToString(pad),
        "KV_SALT" to b64.encodeToString(salt)
    )
}

android {
    namespace = "com.finora.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.finora.app"
        minSdk = 26
        targetSdk = 35
        versionCode = versionProps.getProperty("VERSION_CODE", "1").toInt()
        versionName = versionProps.getProperty("VERSION_NAME", "1.0.0")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Release signing is configured only when the keystore and its passwords are provided
        // through local.properties or environment variables (FINORA_KEYSTORE_FILE,
        // FINORA_KEYSTORE_PASSWORD, FINORA_KEY_ALIAS, FINORA_KEY_PASSWORD).
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // Release-optimised (R8, not debuggable) but signed with the debug key, so it installs
        // over a debug build and keeps its data. Use it to judge speed: debug Compose is much slower.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
            proguardFile("proguard-benchmark.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Robolectric (DB stress tests under app/src/test/.../stress/db) reads the merged manifest/resources.
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Stress tests (up to 1M rows, ~20 min) run only with -Pstress:
//   ./gradlew testDebugUnitTest -Pstress
tasks.withType<Test>().configureEach {
    maxHeapSize = "4g"
    if (!project.hasProperty("stress")) {
        exclude("**/stress/scale/**", "**/stress/db/**")
    }
}

ksp {
    // Export Room schemas so every future migration can be checked against them.
    arg("room.schemaLocation", "$projectDir/schemas")
}

androidComponents {
    onVariants { variant ->
        val isRelease = variant.buildType == "release"
        val certSha256 = if (isRelease) {
            signingCertSha256(releaseStoreFile, releaseStorePassword, releaseKeyAlias)
        } else {
            signingCertSha256(debugStoreFile, "android", "androiddebugkey")
        }
        val appId = variant.applicationId.get()
        keyVaultFields(secret("GEMINI_API_KEY"), certSha256, appId).forEach { (name, value) ->
            variant.buildConfigFields.put(
                name,
                com.android.build.api.variant.BuildConfigField("String", "\"$value\"", null)
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.paging)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.paging.runtime.ktx)
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlin.csv.jvm)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
