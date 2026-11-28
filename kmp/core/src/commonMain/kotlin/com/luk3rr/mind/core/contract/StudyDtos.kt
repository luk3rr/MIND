/*
 * Filename: StudyDtos.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonElement

private const val MAX_STEPS_TEXT = 80
private const val MAX_RATING = 4
private const val MAX_DURATION_MS = 86_400_000

/** An input that names only the workspace; many channels take nothing else. */
@Serializable
data class WorkspaceOnlyInput(val workspaceId: Int) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
    }
}

/** The answer of a channel that returns nothing: an object without fields. */
@Serializable
class EmptyOutput

/** `study:today` input. */
@Serializable
data class StudyTodayInput(val workspaceId: Int, val filter: StudyFilter? = null) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
    }
}

/** One choice of a filter: the topic, material or subtype, with its label and how many items it holds. */
@Serializable
data class Facet(val key: JsonElement, val label: String, val count: Int)

@Serializable
data class StudyFacets(
    val topics: List<Facet>,
    val materials: List<Facet>,
    val subtypes: List<Facet>,
    val cards: Int,
    val questions: Int,
)

/** The settings of the study, as `study:today` and `study:saveSettings` answer them. */
@Serializable
data class StudySettingsInfo(
    val newPerDay: Int,
    val dailyGoal: Int,
    val desiredRetention: Double,
    val maximumInterval: Int,
    val learningSteps: String,
    val relearningSteps: String,
    val enableFuzz: Boolean,
)

/** `study:today` output: the counts of the day, the settings, what "restore defaults" goes back to, and the facets. */
@Serializable
data class TodayStudy(
    val counts: StudyCounts,
    val settings: StudySettingsInfo,
    val defaults: StudySettingsInfo,
    val facets: StudyFacets,
)

/** `study:rate` input. */
@Serializable
data class StudyRateInput(val workspaceId: Int, val itemId: Int, val rating: Int, val durationMs: Int? = null) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(itemId >= 1) { "itemId starts at 1" }
        require(rating in 1..MAX_RATING) { "rating is 1 to 4" }
        require(durationMs == null || durationMs in 0..MAX_DURATION_MS) { "durationMs is 0 to a day" }
    }
}

/** `study:undo` output: the card that was reverted, or `null` when there was nothing to undo. */
@Serializable
data class StudyUndoOutput(val itemId: Int?)

/** `study:saveSettings` input; only the fields that are sent change. */
@Serializable
data class StudySaveSettingsInput(
    val workspaceId: Int,
    val newPerDay: Int? = null,
    val dailyGoal: Int? = null,
    val desiredRetention: Double? = null,
    val maximumInterval: Int? = null,
    val learningSteps: String? = null,
    val relearningSteps: String? = null,
    val enableFuzz: Boolean? = null,
) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(learningSteps == null || learningSteps.length <= MAX_STEPS_TEXT) { "learningSteps is too long" }
        require(relearningSteps == null || relearningSteps.length <= MAX_STEPS_TEXT) { "relearningSteps is too long" }
    }
}

/** `today:summary` output. */
@Serializable
data class TodaySummary(
    val materials: Int,
    val cards: Int,
    val questions: Int,
    /** Answers whose feedback is ready and not seen yet. */
    val pendingFeedback: Int,
) {
    init {
        require(materials >= 0 && cards >= 0 && questions >= 0 && pendingFeedback >= 0) { "counts are not negative" }
    }
}
