/*
 * Filename: practice/PracticeSettingsRules.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.practice

import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.contract.PracticeSaveSettingsInput
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.core.contract.PracticeSettingsPair
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore

private const val FEEDBACK_KEY = "practice.feedback"
private const val CONFIDENCE_KEY = "practice.confidence"
private const val INTERLEAVE_KEY = "study.interleave"

private val DEFAULTS = PracticeSettingsInfo(FeedbackMode.IMMEDIATE, confidence = false, interleave = false)

private val WIRE =
    mapOf(
        "immediate" to FeedbackMode.IMMEDIATE,
        "block" to FeedbackMode.BLOCK,
        "next_day" to FeedbackMode.NEXT_DAY,
    )

private fun FeedbackMode.wire() = WIRE.entries.first { it.value == this }.key

/** The settings of the study practices, kept as plain keys in `meta`; the defaults keep the old behaviour. */
internal object PracticeSettingsRules {
    fun defaults(): PracticeSettingsInfo = DEFAULTS

    suspend fun read(store: WorkspaceStore): PracticeSettingsInfo {
        val stored = store.meta()
        return PracticeSettingsInfo(
            feedback = WIRE[stored[FEEDBACK_KEY]] ?: DEFAULTS.feedback,
            confidence = stored[CONFIDENCE_KEY]?.let { it == "1" } ?: DEFAULTS.confidence,
            interleave = stored[INTERLEAVE_KEY]?.let { it == "1" } ?: DEFAULTS.interleave,
        )
    }

    suspend fun pair(store: WorkspaceStore) = Result.Ok(PracticeSettingsPair(read(store), defaults()))

    /** Saves the fields that were sent in one transaction; the types were checked when the input was decoded. */
    suspend fun save(store: WritableWorkspaceStore, input: PracticeSaveSettingsInput): Result<PracticeSettingsInfo> {
        store.write {
            input.feedback?.let { saveMeta(FEEDBACK_KEY, it.wire()) }
            input.confidence?.let { saveMeta(CONFIDENCE_KEY, if (it) "1" else "0") }
            input.interleave?.let { saveMeta(INTERLEAVE_KEY, if (it) "1" else "0") }
        }
        return Result.Ok(read(store))
    }
}
