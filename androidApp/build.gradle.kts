import java.io.FileInputStream
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val keystorePropertiesFile = rootProject.file("androidApp/key.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        load(FileInputStream(keystorePropertiesFile))
    }
}

// CI supplies these via env (see .github/workflows/android-release.yml);
// local/dev builds fall back to the checked defaults.
val ciVersionCode = System.getenv("VERSION_CODE")?.trim()?.toIntOrNull()
val ciVersionName = System.getenv("VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
val appVersionName = ciVersionName ?: "1.0"

// Analytics config is injected locally/CI, not committed. Missing values simply
// disable the pinger, so forks and debug builds never hit the production Worker.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun configValue(envName: String, propertyName: String): String =
    System.getenv(envName)?.trim()?.takeIf { it.isNotEmpty() }
        ?: localProperties.getProperty(propertyName)?.trim().orEmpty()

val analyticsUrl = configValue("ANALYTICS_URL", "analytics.url")
    .ifEmpty { "https://viit-analytics.nxd2k26.workers.dev" }
val analyticsKey = configValue("ANALYTICS_KEY", "analytics.key")

// The release changelog for this version, embedded so "What's new" works
// offline and never depends on version.json being reachable.
val changelogText = rootProject.file("changelog/$appVersionName.md")
    .takeIf { it.exists() }
    ?.readLines()
    ?.map { it.trim().removePrefix("* ").removePrefix("- ").trim() }
    ?.filter { it.isNotEmpty() && !it.startsWith("#") }
    ?.joinToString("\n")
    .orEmpty()

fun String.asBuildConfigLiteral(): String = "\"" +
    replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\r", "")
        .replace("\n", "\\n") +
    "\""

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    testImplementation(libs.junit)
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    // Compose UI for the in-app update overlay (pill + update dialog)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)

    // Ktor Client (versions live in gradle/libs.versions.toml)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)

    // Kotlinx Serialization
    implementation(libs.kotlinx.serialization.json)

    // Coroutines (Main dispatcher for widget toasts + background workers)
    implementation(libs.kotlinx.coroutines.android)

    // Encrypted credential storage (widget reads the shared credential store)
    implementation(libs.androidx.security.crypto)

    // Periodic background work: widget refresh, danger alerts, update notice.
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.fragment.ktx)

    // Lifecycle & ViewModel for Compose
    implementation(libs.androidx.lifecycle.viewmodelCompose)
    implementation(libs.androidx.glance)
    implementation(libs.androidx.glance.appwidget)
}

android {
    namespace = "com.vignan.tracker"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.vignan.tracker"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = ciVersionCode ?: 1
        versionName = appVersionName

        buildConfigField("String", "ANALYTICS_URL", analyticsUrl.asBuildConfigLiteral())
        buildConfigField("String", "ANALYTICS_KEY", analyticsKey.asBuildConfigLiteral())
        buildConfigField("String", "CHANGELOG", changelogText.asBuildConfigLiteral())
    }

    // Compile-time distribution split:
    //   github -> sideloaded APK, in-app updater reads version.json
    //   play   -> Play Store AAB, Play owns updates
    // The two flavors contain different updater code and different manifest
    // permissions, so a Play build can never fall back to self-updating.
    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            buildConfigField("String", "DISTRIBUTION", "\"github\"")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("String", "DISTRIBUTION", "\"play\"")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
            }
        }
    }
    buildTypes {
        debug {
            // Side-by-side install: the debug package (com.vignan.tracker.debug)
            // coexists with release, so testing builds never overwrite the real app
            // (and vice versa — different package, no signature clash on install).
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // Minify/shrink stays off for now: turning it on caused issues in
            // this app (owner decision, Dec 2026). Revisit with tested rules.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (keystorePropertiesFile.exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // Per-ABI splits + universal APK, enabled only by CI's GitHub APK build so
    // local dev builds stay single-APK
    // (ENABLE_ABI_SPLITS=true ./gradlew assembleGithubRelease).
    if (System.getenv("ENABLE_ABI_SPLITS") == "true") {
        splits {
            abi {
                isEnable = true
                reset() // drop AGP's default filter set (includes dead ABIs)
                include("armeabi-v7a", "arm64-v8a", "x86_64")
                isUniversalApk = true
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Debug builds outrank published ones: the updater compares versionCodes, and a
// local build left at 1 always looked older than the manifest.
androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        variant.outputs.forEach { output ->
            output.versionCode.set(9_000_000 + (ciVersionCode ?: 1))
        }
    }
}

dependencies {
    // Play-distributed builds use Google Play's update mechanism instead of
    // downloading and installing APKs themselves. Declared after the android
    // block because product-flavor configurations don't exist until then.
    "playImplementation"("com.google.android.play:app-update:2.1.0")

    // app-update pulls play-services-basement, which drags in fragment 1.0.0.
    // Lint requires >=1.3.0 for ComponentActivity's ActivityResult APIs.
    "playImplementation"(libs.androidx.fragment.ktx)
}
