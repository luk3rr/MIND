/*
 * Filename: StudySettingsRules.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore

private const val MAX_NEW_PER_DAY = 500
private const val MAX_DAILY_GOAL = 2000
private const val MAX_INTERVAL_DAYS = 36_500
private const val MAX_STEPS = 5
private const val MIN_RETENTION = 0.7
private const val MAX_RETENTION = 0.99
private const val INVALID = "Configurações de estudo inválidas."

/** The settings a workspace starts with, as the rows of `meta` hold them. */
private val DEFAULTS =
    mapOf(
        "new_per_day" to "20",
        "daily_goal" to "40",
        "desired_retention" to "0.9",
        "maximum_interval" to "36500",
        "learning_steps" to "1m 10m",
        "relearning_steps" to "10m",
        "enable_fuzz" to "true",
    )

/** The settings of the study: what is stored, the defaults, and the rules for changing them. */
internal object StudySettingsRules {
    /** The settings a workspace starts with, and what "restore defaults" goes back to. */
    fun defaults(): StudySettingsInfo = from(emptyMap())

    suspend fun read(store: WorkspaceStore): StudySettingsInfo = from(store.meta())

    private fun from(stored: Map<String, String>): StudySettingsInfo {
        val merged = DEFAULTS + stored
        fun number(key: String) = merged.getValue(key).toDoubleOrNull() ?: DEFAULTS.getValue(key).toDouble()
        return StudySettingsInfo(
            newPerDay = number("new_per_day").toInt(),
            dailyGoal = number("daily_goal").toInt(),
            desiredRetention = number("desired_retention"),
            maximumInterval = number("maximum_interval").toInt(),
            learningSteps = merged.getValue("learning_steps"),
            relearningSteps = merged.getValue("relearning_steps"),
            enableFuzz = merged.getValue("enable_fuzz") != "false",
        )
    }

    /** Checks the fields that were sent; each wrong one is named in the error, and nothing is saved then. */
    suspend fun save(store: WritableWorkspaceStore, input: StudySaveSettingsInput): Result<StudySettingsInfo> {
        val draft = Draft()
        draft.whole(input.newPerDay, "newPerDay", "new_per_day", 0..MAX_NEW_PER_DAY, "Use de 0 a $MAX_NEW_PER_DAY.")
        draft.whole(input.dailyGoal, "dailyGoal", "daily_goal", 1..MAX_DAILY_GOAL, "Use de 1 a $MAX_DAILY_GOAL.")
        input.desiredRetention?.let {
            if (it in MIN_RETENTION..MAX_RETENTION) {
                draft.values["desired_retention"] = it.toString()
            } else {
                draft.errors += FieldError("desiredRetention", "Use de 0,70 a 0,99.")
            }
        }
        draft.whole(
            input.maximumInterval,
            "maximumInterval",
            "maximum_interval",
            1..MAX_INTERVAL_DAYS,
            "Use de 1 a $MAX_INTERVAL_DAYS dias.",
        )
        draft.steps(input.learningSteps, "learningSteps", "learning_steps")
        draft.steps(input.relearningSteps, "relearningSteps", "relearning_steps")
        input.enableFuzz?.let { draft.values["enable_fuzz"] = it.toString() }
        if (draft.errors.isNotEmpty()) return fail(ErrorCode.VALIDATION_ERROR, INVALID, draft.errors)
        store.write { draft.values.forEach { (key, value) -> saveMeta(key, value) } }
        return Result.Ok(read(store))
    }

    /** The changes a request would make, and the fields that cannot be accepted. */
    private class Draft {
        val values = linkedMapOf<String, String>()
        val errors = mutableListOf<FieldError>()

        fun whole(value: Int?, field: String, key: String, range: IntRange, message: String) {
            if (value == null) return
            if (value in range) values[key] = value.toString() else errors += FieldError(field, message)
        }

        fun steps(text: String?, field: String, key: String) {
            if (text == null) return
            val steps = parseSteps(text)
            if (steps == null) {
                errors +=
                    FieldError(
                        field,
                        "Use passos como \"1m 10m\" (m = minutos, h = horas, d = dias), no máximo $MAX_STEPS.",
                    )
            } else {
                values[key] = steps.joinToString(" ")
            }
        }
    }
}
