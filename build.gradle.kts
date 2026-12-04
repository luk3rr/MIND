/*
 * Filename: build.gradle.kts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
}

// The unused import rule is off by default in ktlint and is only honoured when set here.
val ktlintRules = mapOf("max_line_length" to "120", "ktlint_standard_no-unused-imports" to "enabled")

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**", "**/.kotlin/**")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**", "**/.kotlin/**")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(layout.projectDirectory.file("config/detekt.yml"))
    source.setFrom(
        "core/src",
        "data/src",
        "ui/src",
        "desktopApp/src",
        "androidApp/src",
    )
}

dependencies {
    kover(project(":core"))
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

// `-Pmind.strict=true` turns compiler warnings into errors; the pre-commit hook builds like that.
val strict = providers.gradleProperty("mind.strict").orNull.toBoolean()

subprojects {
    tasks.withType<KotlinCompilationTask<*>>().configureEach {
        compilerOptions.allWarningsAsErrors.set(strict)
    }
}

// A failing test says why in the log (the CI has no other way to show it).
subprojects {
    tasks.withType<Test>().configureEach {
        testLogging {
            events("failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}
