// tor-android needs the Android 37.2 SDK to compile against, which needs a
// recent Android Gradle Plugin. These are the same versions the Flutter build used.
plugins {
    id("com.android.application") version "9.3.1" apply false
    id("org.jetbrains.kotlin.android") version "2.4.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false
}
