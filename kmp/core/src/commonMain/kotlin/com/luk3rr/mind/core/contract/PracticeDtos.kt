/*
 * Filename: PracticeDtos.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val MAX_EXCLUDED = 1000
private const val MAX_ANSWER = 8
private const val MAX_SECONDS = 86_400.0
private const val MAX_CONFIDENCE = 3
private const val MAX_FEEDBACK_LIMIT = 200
private const val MAX_BLOCK = 100
private const val MAX_ROUND_ID = 64

private fun positive(value: Int?, name: String) = require(value == null || value >= 1) { "$name starts at 1" }

private fun seconds(value: Double?) = require(value == null || value in 0.0..MAX_SECONDS) { "seconds is 0 to 86400" }

private fun confidence(value: Int?) = require(value == null || value in 1..MAX_CONFIDENCE) { "confidence is 1 to 3" }

/** One alternative of a question, without the reason it is right or wrong. */
@Serializable
data class QuestionOption(val key: String, val text: String)

/** A question as it is shown before answering: no answer key, comment or quote. */
@Serializable
data class QuestionView(
    val id: Int,
    val statement: String,
    val subtype: String,
    val topic: String?,
    val options: List<QuestionOption>,
    /** Only the pictures of the statement and of the options. */
    val images: JsonObject? = null,
) {
    /** Whether the statement or an option carries a picture. */
    val hasImages: Boolean get() = images?.isNotEmpty() == true
}

/** An alternative with the reason it is right or wrong, shown in the feedback. */
@Serializable
data class FeedbackOption(val key: String, val text: String, val why: String)

/** The answer to one attempt, with the answer key and the comment. */
@Serializable
data class Feedback(
    val attemptId: Int,
    val itemId: Int,
    val statement: String,
    val correct: Boolean,
    val answer: String,
    val correctKey: String,
    val explanation: String,
    val options: List<FeedbackOption>,
    val confidence: Int?,
    val answeredAt: String,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val pdfSource: JsonElement? = null,
    val images: JsonObject? = null,
)

@Serializable
data class PracticeCounts(
    val unseen: Int,
    val retry: Int,
    val answeredToday: Int,
    val correctToday: Int,
    val toPractice: Int,
)

/** `practice:next` input. */
@Serializable
data class PracticeNextInput(
    val workspaceId: Int,
    val filter: StudyFilter? = null,
    val redo: Boolean? = null,
    val exclude: List<Int>? = null,
    val mix: MixRequest? = null,
) {
    init {
        positive(workspaceId, "workspaceId")
        require(exclude == null || exclude.size <= MAX_EXCLUDED) { "exclude has at most 1000 ids" }
        exclude?.forEach { positive(it, "an excluded id") }
    }
}

/** A question of the queue, with how it was answered before. */
@Serializable
data class PracticeQuestionInfo(val item: QuestionView, val attempts: Int, val lastCorrect: Boolean?)

@Serializable
data class PracticeNextOutput(val question: PracticeQuestionInfo?, val counts: PracticeCounts, val mixKey: String?)

/** `practice:counts` input. */
@Serializable
data class PracticeCountsInput(val workspaceId: Int, val filter: StudyFilter? = null) {
    init {
        positive(workspaceId, "workspaceId")
    }
}

/** `practice:answer` input. */
@Serializable
data class PracticeAnswerInput(
    val workspaceId: Int,
    val itemId: Int,
    val answer: String,
    val seconds: Double? = null,
    /** How sure the student is: 1 a guess, 2 think so, 3 certain; required when the setting asks for it. */
    val confidence: Int? = null,
) {
    init {
        positive(workspaceId, "workspaceId")
        require(itemId >= 1) { "itemId starts at 1" }
        require(answer.length <= MAX_ANSWER) { "answer is at most 8 characters" }
        seconds(seconds)
        confidence(confidence)
    }
}

@Serializable
data class PracticeAnswerOutput(val attemptId: Int, val feedback: Feedback?, val releaseAt: String?)

@Serializable
enum class FeedbackMode {
    @SerialName("immediate")
    IMMEDIATE,

    @SerialName("block")
    BLOCK,

    @SerialName("next_day")
    NEXT_DAY,
}

/** The settings of the practices, as `practice:settings` and `practice:saveSettings` answer them. */
@Serializable
data class PracticeSettingsInfo(val feedback: FeedbackMode, val confidence: Boolean, val interleave: Boolean)

/** `practice:settings` output: what is saved and what "restore defaults" goes back to. */
@Serializable
data class PracticeSettingsPair(val settings: PracticeSettingsInfo, val defaults: PracticeSettingsInfo)

/** `practice:saveSettings` input; only the fields that are sent change. */
@Serializable
data class PracticeSaveSettingsInput(
    val workspaceId: Int,
    val feedback: FeedbackMode? = null,
    val confidence: Boolean? = null,
    val interleave: Boolean? = null,
) {
    init {
        positive(workspaceId, "workspaceId")
    }
}

@Serializable
data class PendingCount(val count: Int)

@Serializable
data class ReleasedCount(val released: Int)

/** `practice:openFeedback` input. */
@Serializable
data class OpenFeedbackInput(val workspaceId: Int, val limit: Int? = null) {
    init {
        positive(workspaceId, "workspaceId")
        require(limit == null || limit in 1..MAX_FEEDBACK_LIMIT) { "limit is 1 to 200" }
    }
}

@Serializable
data class OpenFeedbackOutput(val entries: List<Feedback>, val remaining: Int)

/** `practice:releaseBlock` input. */
@Serializable
data class ReleaseBlockInput(val workspaceId: Int, val attemptIds: List<Int>) {
    init {
        positive(workspaceId, "workspaceId")
        require(attemptIds.size in 1..MAX_BLOCK) { "attemptIds has 1 to 100 ids" }
        attemptIds.forEach { positive(it, "an attempt id") }
    }
}

@Serializable
data class ReleaseBlockOutput(val entries: List<Feedback>)

/** `pretest:start` input. */
@Serializable
data class PretestStartInput(val workspaceId: Int, val materialId: Int, val count: Int) {
    init {
        positive(workspaceId, "workspaceId")
        positive(materialId, "materialId")
    }
}

@Serializable
data class PretestRound(val roundId: String, val questions: List<QuestionView>, val available: Int)

/** `pretest:answer` input. */
@Serializable
data class PretestAnswerInput(
    val workspaceId: Int,
    val roundId: String,
    val itemId: Int,
    val answer: String,
    val seconds: Double? = null,
    val confidence: Int? = null,
) {
    init {
        positive(workspaceId, "workspaceId")
        require(roundId.length in 1..MAX_ROUND_ID) { "roundId is 1 to 64 characters" }
        require(itemId >= 1) { "itemId starts at 1" }
        require(answer.length <= MAX_ANSWER) { "answer is at most 8 characters" }
        seconds(seconds)
        confidence(confidence)
    }
}

/** `pretest:summary` input. */
@Serializable
data class PretestSummaryInput(val workspaceId: Int, val roundId: String) {
    init {
        positive(workspaceId, "workspaceId")
        require(roundId.length in 1..MAX_ROUND_ID) { "roundId is 1 to 64 characters" }
    }
}

@Serializable
data class PretestSummary(val total: Int, val correct: Int, val entries: List<Feedback>)

/** `pretest:history` input. */
@Serializable
data class PretestHistoryInput(val workspaceId: Int, val materialId: Int) {
    init {
        positive(workspaceId, "workspaceId")
        positive(materialId, "materialId")
    }
}

@Serializable
data class PretestRoundInfo(val roundId: String, val answeredAt: String, val total: Int, val correct: Int)

@Serializable
data class PretestHistory(val rounds: List<PretestRoundInfo>)
