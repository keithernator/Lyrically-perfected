// Top-level build file — plugin versions shared by all modules.
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
    // Firebase (applied only when google-services.json is present)
    id("com.google.gms.google-services") version "4.4.2" apply false
}
