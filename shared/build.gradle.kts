import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Code shared by the Android app (:app) and the web PWA (:web): domain models, use cases,
// repository interfaces, view models and Compose screens. Platform code stays in the apps.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser() }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.datetime)
            api(libs.kotlinx.serialization.json)
            api(libs.androidx.room.common)
            api(libs.koin.core)
            api(libs.koin.compose)
            api(libs.koin.compose.viewmodel)
            api(compose.runtime)
            api(compose.foundation)
            api(compose.material3)
            api(compose.materialIconsExtended)
            api(compose.ui)
            api(compose.components.resources)
            api(compose.components.uiToolingPreview)
            api(libs.jb.lifecycle.viewmodel.compose)
            api(libs.jb.lifecycle.runtime.compose)
            api(libs.jb.navigation.compose)
        }
        val androidUnitTest by getting {
            dependencies {
                implementation(libs.junit)
                implementation(libs.robolectric)
                implementation(libs.androidx.test.core)
            }
        }
        androidMain.dependencies {
            api(libs.androidx.datastore.preferences)
            api(libs.androidx.paging.runtime.ktx)
            api(libs.androidx.paging.compose)
            api(libs.androidx.activity.compose)
            api(libs.koin.android)
            implementation(libs.androidx.biometric)
            implementation(libs.androidx.core.ktx)
        }
    }
}

android {
    namespace = "com.finora.shared"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.finora.app.resources"
    generateResClass = always
}

// Scale tests (up to 1M rows) run only with -Pstress, like in :app.
tasks.withType<Test>().configureEach {
    maxHeapSize = "4g"
    if (!project.hasProperty("stress")) exclude("**/stress/scale/**")
}
