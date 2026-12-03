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
}

// The version of the installer, which the app also needs to know to tell when a newer one is out.
val mindVersion = providers.gradleProperty("mind.version").get()

compose.desktop {
    application {
        jvmArgs += "-Dmind.version=$mindVersion"
        jvmArgs += listOfNotNull(providers.gradleProperty("mind.tab").orNull?.let { "-Dmind.tab=$it" })
        mainClass = "com.luk3rr.mind.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi)
            packageName = "mind"
            packageVersion = mindVersion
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
