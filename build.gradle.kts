plugins {
    alias(libs.plugins.android.application) apply false
    // On the classpath so AGP's built-in Kotlin runs at the catalog's Kotlin version.
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktlint) apply false
}
