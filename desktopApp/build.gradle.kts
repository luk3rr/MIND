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
    alias(libs.plugins.kover)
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

// The license of the app and the notices of what it ships go inside every installer, in `resources/legal`.
val legalResources =
    tasks.register<Sync>("legalResources") {
        from(rootProject.file("LICENSE"), rootProject.file("NOTICE"), rootProject.file("LICENSES.md"))
        from(rootProject.file("licenses"))
        into(layout.buildDirectory.dir("app-resources/common/legal"))
    }

// The native library of the engine of EPUB and MOBI, which `:data` builds, goes in `resources/native`.
val mupdfDir = rootProject.layout.projectDirectory.dir("build/mupdf/${libs.versions.mupdf.get()}")
val mupdfResources =
    tasks.register<Sync>("mupdfResources") {
        dependsOn(":data:buildMupdf")
        from(mupdfDir) { include("*.so", "*.dll") }
        into(layout.buildDirectory.dir("app-resources/common/native"))
    }

tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(legalResources, mupdfResources) }

// Running from the sources takes the library where it was built; the last value of a property wins.
tasks.withType<JavaExec>().configureEach {
    dependsOn(":data:buildMupdf")
    doFirst { jvmArgs("-Djava.library.path=${mupdfDir.asFile}") }
}

// The class AWT gives the windows: the name of the main class, with the dots replaced.
val appMainClass = "com.luk3rr.mind.desktop.MainKt"
val fixDeb =
    tasks.register<Exec>("fixDeb") {
        commandLine(
            rootProject.file("scripts/fix-deb.sh").absolutePath,
            layout.buildDirectory
                .dir("compose/binaries/main/deb")
                .get()
                .asFile.absolutePath,
            appMainClass.replace('.', '-'),
        )
    }

tasks.matching { it.name == "packageDeb" }.configureEach { finalizedBy(fixDeb) }

compose.desktop {
    application {
        jvmArgs += "-Dmind.version=$mindVersion"
        // SQLite, Skia and Tesseract load native libraries; newer Java versions require saying so.
        jvmArgs += "--enable-native-access=ALL-UNNAMED"
        jvmArgs += listOfNotNull(providers.gradleProperty("mind.tab").orNull?.let { "-Dmind.tab=$it" })
        // Where the installer puts the native library of MuPDF, which loads by name.
        jvmArgs += "-Djava.library.path=\$APPDIR/resources/native"
        mainClass = appMainClass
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
            copyright = "Copyright (C) 2026 Lucas Araújo. AGPL-3.0-or-later"
            appResourcesRootDir.set(layout.buildDirectory.dir("app-resources"))
            linux {
                iconFile.set(project.file("icons/mind.png"))
                // The package the app had before it was rewritten: installing this one replaces it.
                packageName = "mind"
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
