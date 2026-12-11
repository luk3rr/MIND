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
    alias(libs.plugins.sonarqube)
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

// The coverage report of the whole app, which goes to SonarCloud. It has no minimum here: the one of the shared core
// is in `core/build.gradle.kts`.
dependencies {
    kover(project(":core"))
    kover(project(":data"))
    kover(project(":ui"))
    kover(project(":desktopApp"))
}

kover {
    reports {
        filters {
            excludes {
                // Same as in `core`: generated members of the data classes of the contract are noise.
                annotatedBy("kotlinx.serialization.Serializable")
            }
        }
    }
}

// SonarCloud finds the sources and tests of each module by itself. The CI runs `sonar` after the tests, which are the
// ones that write the coverage report.
sonar {
    properties {
        property("sonar.organization", "luk3rr")
        property("sonar.projectKey", "luk3rr_MIND")
        property("sonar.host.url", "https://sonarcloud.io")
        // "Previous version" as the New Code definition compares against the version before this one.
        property("sonar.projectVersion", providers.gradleProperty("mind.version").get())
        property(
            "sonar.coverage.jacoco.xmlReportPaths",
            layout.buildDirectory.file("reports/kover/report.xml").get().asFile.path,
        )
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
