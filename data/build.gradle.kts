/*
 * Filename: build.gradle.kts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kover)
    alias(libs.plugins.sqldelight)
}

// The SQL migrations are the source of truth of the schema (ADR-1). They are turned into Kotlin source so every
// target knows the same migration ids and statements. A migration that shipped is never edited.
val migrationsDir = layout.projectDirectory.dir("migrations")
val generatedMigrations = layout.buildDirectory.dir("generated/migrations/kotlin")
val generateMigrations by tasks.registering {
    inputs.dir(migrationsDir)
    outputs.dir(generatedMigrations)
    doLast {
        fun render(folder: String): String =
            migrationsDir.dir(folder).asFile.listFiles { file -> file.name.endsWith(".sql") }
                .orEmpty()
                .sortedBy { it.name }
                .joinToString(",\n") { file ->
                    val sql = file.readText().replace("$", "\${'$'}{'$'}")
                    "        Migration(\"${file.name}\", \"\"\"$sql\"\"\")"
                }
        generatedMigrations.get().asFile.deleteRecursively()
        val out = generatedMigrations.get().asFile.resolve("com/luk3rr/mind/data")
        out.mkdirs()
        out.resolve("GeneratedMigrations.kt").writeText(
            """package com.luk3rr.mind.data

/** The migrations of `data/migrations`, copied at build time. Do not edit. */
object GeneratedMigrations {
    val app: List<Migration> = listOf(
${render("app")},
    )

    val workspace: List<Migration> = listOf(
${render("workspace")},
    )

    val planning: List<Migration> = listOf(
${render("planning")},
    )

    val collections: List<Migration> = listOf(
${render("collections")},
    )

    val acervo: List<Migration> = listOf(
${render("acervo")},
    )
}
""",
        )
    }
}

// The reference data frozen from the app MIND was rewritten from (fixtures/parity).
val parityResources = layout.buildDirectory.dir("parity-resources")
val syncParityFixtures by tasks.registering(Sync::class) {
    from(rootProject.layout.projectDirectory.dir("fixtures/parity"))
    // The static test vectors of the LAN sync protocol (docs/sync-protocol.md).
    from(rootProject.layout.projectDirectory.dir("fixtures/sync")) { into("sync") }
    into(parityResources.map { it.dir("parity") })
}

// The engine of the books whose text flows (EPUB, MOBI) on the desktop, built from the official sources.
val mupdfDir = rootProject.layout.projectDirectory.dir("build/mupdf/${libs.versions.mupdf.get()}")
val onWindows = System.getProperty("os.name").startsWith("Windows")
val buildMupdf by tasks.registering(Exec::class) {
    val script = rootProject.file("scripts/build-mupdf.sh")
    inputs.file(script)
    inputs.property("version", libs.versions.mupdf.get())
    outputs.files(
        mupdfDir.file("mupdf.jar"),
        mupdfDir.file(if (onWindows) "mupdf_java64.dll" else "libmupdf_java64.so"),
        mupdfDir.file("COPYING"),
    )
    // The `bash` on the path of Windows may be the one of WSL, which builds for Linux.
    val bash = if (onWindows) "${System.getenv("ProgramFiles")}/Git/bin/bash.exe" else "bash"
    commandLine(bash, script.invariantSeparatorsPath)
}
tasks.withType<Test>().matching { it.name == "desktopTest" }.configureEach {
    dependsOn(buildMupdf)
    jvmArgs("-Djava.library.path=${mupdfDir.asFile}")
}

val nativePlatform =
    if (System.getProperty("os.name").startsWith("Windows")) "windows-x86_64" else "linux-x86_64"

kotlin {
    jvmToolchain(21)
    jvm("desktop")
    android {
        namespace = "com.luk3rr.mind.data"
        compileSdk = 37
        minSdk = 30
        withHostTest {}
        packaging {
            // Every BouncyCastle jar carries the same license text; the licenses are listed in LICENSES.md.
            resources.pickFirsts += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md")
        }
        withDeviceTest {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    // Applied explicitly because the dependsOn edges below would otherwise switch the default template off.
    applyDefaultHierarchyTemplate()
    sourceSets {
        // Code that uses the JVM API (files, hashes) and runs the same on the desktop and on Android.
        val jvmShared by creating {
            dependsOn(commonMain.get())
            // Self-signed device certificates for the pinned TLS channel of the LAN sync.
            dependencies {
                implementation(libs.bouncycastle.pkix)
                // The main text of a web page (decision M-29).
                implementation(libs.readability4j)
                implementation(libs.jsoup)
            }
        }
        named("desktopMain") {
            dependsOn(jvmShared)
            // Finding paired devices on the local network (multicast DNS) on the desktop; Android has its own.
            // PDF text and pages (decision M-26); Android has its own engine (PDFium).
            dependencies {
                implementation(libs.jmdns)
                implementation(libs.pdfbox)
                implementation(files(mupdfDir.file("mupdf.jar")) { builtBy(buildMupdf) })
                // OCR of scanned pages with Tesseract built into the app (decision M-28). The native libraries are
                // those of the system that builds, which is also the system its installer is for.
                listOf(libs.javacpp, libs.leptonica, libs.tesseract).forEach { library ->
                    val module = library.get()
                    implementation(module)
                    implementation("${module.module}:${module.versionConstraint.requiredVersion}:$nativePlatform")
                }
            }
        }
        named("androidMain") {
            dependsOn(jvmShared)
            dependencies {
                // PDF pages, text and table of contents on Android. Guava only serves the page cache of the
                // binding, which is not used here.
                implementation(libs.pdfiumandroid.get().toString()) { exclude(group = "com.google.guava") }
                // EPUB and MOBI (ADR-1).
                implementation(libs.mupdf.android)
            }
        }
        commonMain {
            kotlin.srcDir(generateMigrations.map { generatedMigrations })
            dependencies {
                implementation(project(":core"))
                implementation(libs.sqldelight.runtime)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.androidx.sqlite.bundled)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        named("androidDeviceTest") {
            // Test data built in code, the same on both platforms.
            kotlin.srcDir("src/sharedTest/kotlin")
            resources.srcDir(syncParityFixtures.map { parityResources })
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.junit)
                implementation(libs.androidx.test.runner)
                implementation(libs.androidx.test.core)
                implementation(libs.androidx.test.ext.junit)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        named("desktopTest") {
            kotlin.srcDir("src/sharedTest/kotlin")
            resources.srcDir(syncParityFixtures.map { parityResources })
            dependencies {
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}

// The size of the random sweeps comes from the environment: a run of another size is another result, never one
// taken from the build cache.
tasks.withType<Test>().configureEach {
    listOf("MIND_SWEEP_SEEDS", "MIND_SWEEP_STEPS").forEach { name ->
        inputs.property(name, providers.environmentVariable(name).orElse(""))
    }
}

sqldelight {
    databases {
        create("AppDatabase") {
            packageName.set("com.luk3rr.mind.data.app")
            srcDirs("src/commonMain/sqldelight/app")
        }
        create("WorkspaceDatabase") {
            packageName.set("com.luk3rr.mind.data.workspace")
            srcDirs("src/commonMain/sqldelight/workspace")
        }
    }
}

// The SonarCloud plugin does not find `jvmShared`, a source set of this project, so the sources are listed here.
sonar {
    properties {
        property(
            "sonar.sources",
            listOf("commonMain", "jvmShared", "desktopMain", "androidMain").map { file("src/$it/kotlin") },
        )
    }
}
