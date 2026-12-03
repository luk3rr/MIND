/*
 * Filename: build.gradle.kts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.license.report)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":core"))
    implementation(project(":data"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.core)
}

// The version of the installer, which the app also needs to know to tell when a newer one is out.
val mindVersion = providers.gradleProperty("mind.version").get()

compose.desktop {
    application {
        jvmArgs += "-Dmind.version=$mindVersion"
        // SQLite, Skia and Tesseract load native libraries; newer Java versions require saying so.
        jvmArgs += "--enable-native-access=ALL-UNNAMED"
        jvmArgs += listOfNotNull(providers.gradleProperty("mind.tab").orNull?.let { "-Dmind.tab=$it" })
        mainClass = "com.luk3rr.mind.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi)
            packageName = "mind"
            packageVersion = mindVersion
            // What jlink puts in the runtime of the installers besides the base of a window; a module that is missing
            // only fails when its code runs, so `mind --self-test` runs over the packaged app.
            modules(
                "java.instrument",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.sql",
                "jdk.httpserver",
                "jdk.unsupported",
            )
            description = "Study tool with spaced repetition over your own materials"
            vendor = "MIND"
            linux {
                iconFile.set(project.file("icons/mind.png"))
                // While the Electron app exists, its package is `mind`: installing this one must not replace it.
                packageName = "mind-kmp"
                shortcut = true
                menuGroup = "Education"
                debMaintainer = "araujolucas@dcc.ufmg.br"
            }
            windows {
                iconFile.set(project.file("icons/mind.ico"))
                shortcut = true
                menu = true
                menuGroup = "MIND"
                // Installed for the person only: no administrator rights.
                perUserInstall = true
                dirChooser = true
                upgradeUuid = "6f0f6a52-1c9b-4b8e-9a53-2d7b3a1f9c44"
            }
        }
    }
}

licenseReport {
    configurations = arrayOf("runtimeClasspath")
    outputDir =
        layout.buildDirectory
            .dir("reports/licenses")
            .get()
            .asFile.path
    renderers =
        arrayOf(
            com.github.jk1.license.render
                .CsvReportRenderer("licenses.csv"),
        )
}
