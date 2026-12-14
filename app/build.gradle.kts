plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "org.overcuriousity.bitvault"
    // 37: the current Compose and AndroidX releases need at least 36. targetSdk stays 35.
    compileSdk = 37
    defaultConfig {
        applicationId = "org.overcuriousity.bitvault"
        minSdk = 26
        targetSdk = 35
        // Defined once, in gradle.properties; release.yml checks the tag against versionName.
        versionCode = providers.gradleProperty("bitvault.versionCode").get().toInt()
        versionName = providers.gradleProperty("bitvault.versionName").get()
    }
    // Signed only when the release environment is complete (see README, Releasing); otherwise
    // the release build stays unsigned, as in CI on push.
    fun env(name: String) = providers.environmentVariable(name).orNull.orEmpty()
    val signRelease = listOf(
        "BITVAULT_KEYSTORE",
        "BITVAULT_KEYSTORE_PASSWORD",
        "BITVAULT_KEY_ALIAS",
        "BITVAULT_KEY_PASSWORD",
    ).all { env(it).isNotEmpty() }
    if (signRelease) {
        signingConfigs.create("release") {
            storeFile = file(env("BITVAULT_KEYSTORE"))
            storePassword = env("BITVAULT_KEYSTORE_PASSWORD")
            keyAlias = env("BITVAULT_KEY_ALIAS")
            keyPassword = env("BITVAULT_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            if (signRelease) signingConfig = signingConfigs.getByName("release")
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
