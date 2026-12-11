/*
 * Filename: build.gradle.kts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

kover {
    reports {
        filters {
            excludes {
                // The data classes of the contract: their generated members (copy, equals, getters)
                // are noise. The parity tests decode every field of them from the frozen payloads.
                annotatedBy("kotlinx.serialization.Serializable")
            }
        }
        verify {
            rule("Minimum line coverage of the shared core") {
                minBound(80)
            }
        }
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

kotlin {
    jvmToolchain(21)
    jvm("desktop")
    android {
        namespace = "com.luk3rr.mind.core"
        compileSdk = 37
        minSdk = 30
        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            // `Flow` is part of the API (`TimeApi.changes`).
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        named("desktopTest") {
            resources.srcDir(syncParityFixtures.map { parityResources })
        }
        named("androidHostTest") {
            resources.srcDir(syncParityFixtures.map { parityResources })
        }
    }
}
