/*
 * Filename: build.gradle.kts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kover)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
    jvm("desktop")
    android {
        namespace = "com.luk3rr.mind.ui"
        compileSdk = 37
        minSdk = 30
        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.markdown.renderer)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        // The QR code of the pairing offer is drawn from the modules zxing computes (Apache-2.0).
        named("desktopMain") {
            dependencies {
                implementation(libs.zxing.core)
                // Esc is the back of the desktop: it goes to the same dispatcher the dialogs and menus listen on.
                implementation(libs.navigationevent.compose)
            }
        }
        named("androidMain") {
            dependencies {
                implementation(libs.zxing.core)
                // The back button of the system and the look of its bars.
                implementation(libs.androidx.activity.compose)
            }
        }
        named("desktopTest") {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.compose.ui.test)
                implementation(libs.compose.ui.test.junit4)
                implementation(libs.navigationevent.compose)
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}
