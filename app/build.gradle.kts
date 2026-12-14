plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.overcuriousity.bitvault"
    // 37: the current Compose and AndroidX releases need at least 36. targetSdk stays 35.
    compileSdk = 37
    defaultConfig {
        applicationId = "org.overcuriousity.bitvault"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    // `BITVAULT_WRITE_FIXTURES=1` makes BvcTest write build/kotlin-alg2.json; an input, so
    // setting it reruns the tests rather than finding them up to date.
    testOptions.unitTests.all { t ->
        t.inputs.property(
            "writeFixtures",
            providers.environmentVariable("BITVAULT_WRITE_FIXTURES").orElse(""),
        )
    }
}

dependencies {
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.core)
    implementation(libs.datastore.prefs)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.coroutines.test)
}
