import java.io.FileInputStream
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing, same approach as pc-ify. CI writes key.properties from the
// repository secrets, so every build is signed with the same key and installs
// over the last one. Without it the debug key is used.
val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("key.properties")
val hasReleaseSigning = keystorePropertiesFile.exists()
if (hasReleaseSigning) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

// Stamped in by GitHub Actions: the short commit hash and the run number.
val gitSha = (project.findProperty("gitSha") as String?) ?: "dev"
val buildNumber = ((project.findProperty("buildNumber") as String?) ?: "0").toInt()

android {
    namespace = "com.zr.securify"
    // tor-android needs Android 37.2 APIs to compile against.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        // Same id as the Flutter build, so this version installs over it and
        // keeps its settings, bookmarks and downloads.
        applicationId = "com.zr.securify"
        // Android 10+: scoped storage for downloads and the WebView profile APIs.
        minSdk = 29
        targetSdk = 36
        // The Flutter builds used small version codes. Starting at 100000
        // keeps every Kotlin build newer.
        versionCode = 100000 + buildNumber
        versionName = gitSha
        buildConfigField("String", "GIT_SHA", "\"$gitSha\"")
        buildConfigField("int", "BUILD_NUMBER", "$buildNumber")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
                storeFile = rootProject.file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Keep rules for Tor's native code (see proguard-rules.pro).
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        // Lint never blocks the APK.
        checkReleaseBuilds = false
        abortOnError = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // Theme.AppCompat styles for the launch screen.
    implementation("androidx.appcompat:appcompat:1.7.1")

    // Modern WebView APIs: per-tab profiles, site data wipe, proxy override,
    // document-start scripts, user-agent client hints.
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    // The built-in video player for downloaded and page videos (same as zrGallery).
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    // Opening RAR files in the archive viewer (zip uses Java's own).
    implementation("com.github.junrar:junrar:7.5.5")
    // Google sign-in (Play services) for backing up to the person's own Google Drive.
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    // Built-in Tor client (Guardian Project / Tor Project). It already
    // includes the control-port client (net.freehaven.tor.control).
    implementation("info.guardianproject:tor-android:0.4.9.18.1")


    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    // Smoke tests that open every screen on an emulator in GitHub Actions.
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
