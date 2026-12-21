import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.getKotlinPluginVersion

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

// Jetpack Compose (tab bar, navigation buttons, floating components).
//
// REQUIRES Kotlin Gradle plugin >= 2.0.0 in the consuming app (Tauri's current
// Android template ships 2.2.x). The Compose compiler is a Kotlin compiler
// plugin whose version must equal the Kotlin compiler's, so instead of applying
// `org.jetbrains.kotlin.plugin.compose` with a hard-coded version (which breaks
// as soon as the app's Kotlin differs, and needs the Gradle Plugin Portal), we
// put the matching `kotlin-compose-compiler-plugin-embeddable` straight on the
// compiler-plugin classpath, versioned from whatever Kotlin Gradle plugin the
// app's build already resolved. It is fetched from mavenCentral(), which every
// Tauri Android project declares. Override with the Gradle property
// `systemComponents.composeCompilerVersion` if the compiler runs a different
// Kotlin version than the Gradle plugin.
val kotlinVersion: String = getKotlinPluginVersion()
val composeCompilerVersion: String =
    (findProperty("systemComponents.composeCompilerVersion") as String?) ?: kotlinVersion

if (kotlinVersion.substringBefore('.').toIntOrNull()?.let { it < 2 } == true) {
    throw GradleException(
        "tauri-plugin-system-components needs Kotlin Gradle plugin >= 2.0.0 for Jetpack " +
            "Compose (found $kotlinVersion). Bump org.jetbrains.kotlin:kotlin-gradle-plugin " +
            "in src-tauri/gen/android/build.gradle.kts.",
    )
}

android {
    namespace = "com.sosweetham.systemcomponents"
    // Compose BOM 2025.08 (Compose 1.9) and androidx.core 1.15 require
    // compileSdk >= 35 here AND in the consuming app (their AAR metadata sets
    // minCompileSdk = 35, enforced by the app's checkDebugAarMetadata), and
    // Compose 1.9 needs Android Gradle Plugin >= 8.8.2 in the app (its lint checks).
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // The Compose compiler, matched to the app's Kotlin (see the note above).
    "kotlinCompilerPluginClasspath"(
        "org.jetbrains.kotlin:kotlin-compose-compiler-plugin-embeddable:$composeCompilerVersion",
    )

    // Provided by the Tauri Android gen project (see register_android_plugin).
    implementation(project(":tauri-android"))
    // Material BottomSheetDialog + AppCompat theming for the native sheet.
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    // Lifecycle observer to dismiss sheets when the host activity is destroyed.
    implementation("androidx.lifecycle:lifecycle-common:2.8.7")

    // Jetpack Compose + Material 3. BOM 2025.08.00 = Compose 1.9 / Material3
    // 1.3.2, built with Kotlin 2.x and readable by Kotlin >= 2.0 compilers.
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // SF Symbol → Material icon mapping (unused icons are stripped by R8).
    implementation("androidx.compose.material:material-icons-extended")
    // ViewTree owners for ComposeViews added beside the WebView.
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
}
