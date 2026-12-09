/*
 * Filename: build.gradle.kts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The APK carries the version of the app; Android only installs over an older versionCode, so 1.2.3 becomes 10203.
val mindVersion = providers.gradleProperty("mind.version").get()
val mindVersionCode =
    mindVersion.split(".").map(String::toInt).let { (major, minor, patch) ->
        require(minor < 100 && patch < 100) { "mind.version $mindVersion does not fit the versionCode scheme" }
        major * 10_000 + minor * 100 + patch
    }

// The release key lives outside the repository (the release workflow writes it from the secrets). Without these
// variables the release build comes out unsigned and the debug build keeps the debug key of the machine.
val releaseKeystore = providers.environmentVariable("MIND_ANDROID_KEYSTORE").orNull

android {
    namespace = "com.luk3rr.mind.android"
    compileSdk = 37

    packaging {
        // Every BouncyCastle jar carries the same license text; the licenses are listed in LICENSES.md.
        resources.pickFirsts += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md")
    }

    defaultConfig {
        applicationId = "com.luk3rr.mind"
        minSdk = 30
        targetSdk = 35
        versionCode = mindVersionCode
        versionName = mindVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Each test runs in a fresh process: the ink library keeps native state that piles up on the emulator.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("MIND_ANDROID_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("MIND_ANDROID_KEY_ALIAS").get()
                // A PKCS12 keystore has one password for the store and the key.
                keyPassword = providers.environmentVariable("MIND_ANDROID_KEY_PASSWORD").orNull ?: storePassword
            }
        }
    }

    buildTypes {
        release {
            // R8 stays off: the app is not shrunk, so reflection in the libraries cannot break in the release build.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":core"))
    implementation(project(":data"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.zxing.android.embedded)
    implementation(libs.androidx.motionprediction)
    implementation(libs.androidx.ink.authoring.compose)
    implementation(libs.androidx.ink.brush)
    implementation(libs.androidx.ink.geometry)
    implementation(libs.androidx.ink.rendering)
    implementation(libs.androidx.ink.strokes)

    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.compose.ui.test.junit4)
    // The reader test adds a material to the database of the app with the SQLite the app itself uses.
    androidTestImplementation(libs.androidx.sqlite.bundled)
}
