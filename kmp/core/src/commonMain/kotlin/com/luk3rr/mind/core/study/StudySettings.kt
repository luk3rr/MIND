/*
 * Filename: StudySettings.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.fsrs.FsrsParameters

private const val MAX_STEPS = 5
private val STEP = Regex("""^([1-9]\d{0,3})([mhd])$""")
private val SEPARATORS = Regex("""[\s,;]+""")

/** `"1m 10m"` as a list of steps, or null when a step is malformed or there are too many. */
internal fun parseSteps(text: String): List<String>? {
    val steps = text.split(SEPARATORS).filter { it.isNotEmpty() }
    return if (steps.size > MAX_STEPS || steps.any { !STEP.matches(it) }) null else steps
}

/** The scheduler parameters stored in the `meta` table, with the defaults of the app. */
internal fun parametersFrom(meta: Map<String, String>): FsrsParameters {
    val defaults = FsrsParameters()
    return FsrsParameters(
        requestRetention = meta["desired_retention"]?.toDoubleOrNull() ?: defaults.requestRetention,
        maximumInterval = meta["maximum_interval"]?.toIntOrNull() ?: defaults.maximumInterval,
        learningSteps = parseSteps(meta["learning_steps"] ?: "1m 10m") ?: emptyList(),
        relearningSteps = parseSteps(meta["relearning_steps"] ?: "10m") ?: emptyList(),
        enableFuzz = (meta["enable_fuzz"] ?: "true") != "false",
    )
}
