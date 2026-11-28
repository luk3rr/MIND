/*
 * Filename: StatsDtos.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_CALIBRATION_DAYS = 365
private const val LEVELS = 3

/** `stats:calibration` input; `days` defaults to 30 in the use case. */
@Serializable
data class StatsCalibrationInput(val workspaceId: Int, val days: Int? = null) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(days == null || days in 1..MAX_CALIBRATION_DAYS) { "days is 1 to 365" }
    }
}

@Serializable
data class StatsSummary(
    val reviewedToday: Int,
    val answeredToday: Int,
    val activityToday: Int,
    val goal: Int,
    val goalMet: Boolean,
    val currentStreak: Int,
    val longestStreak: Int,
    val totalReviews: Int,
    val totalAttempts: Int,
)

/** What is known about one topic: how many items, how they were answered, and how sure that is. */
@Serializable
data class TopicStat(
    val topicId: Int?,
    val name: String?,
    val cards: Int,
    val questions: Int,
    val cardReviews: Int,
    val cardPasses: Int,
    val questionAttempts: Int,
    val questionCorrect: Int,
    val events: Int,
    val accuracy: Double?,
    val cardAccuracy: Double?,
    val questionAccuracy: Double?,
    val smallSample: Boolean,
)

@Serializable
data class RetentionDay(val day: String, val reviews: Int, val passes: Int, val rate: Double?)

@Serializable
data class Retention(val rate: Double?, val reviews: Int, val days: List<RetentionDay>)

@Serializable
data class ActivityDay(val day: String, val reviews: Int, val attempts: Int, val total: Int)

/** `stats:overview` output. */
@Serializable
data class StatsOverview(
    val summary: StatsSummary,
    val topics: List<TopicStat>,
    val weakest: List<TopicStat>,
    val retention: Retention,
    val activity: List<ActivityDay>,
)

@Serializable
enum class CalibrationFlag {
    @SerialName("overconfident")
    OVERCONFIDENT,
}

/** How often the answers were right at one level of confidence (1 guess, 2 think so, 3 certain). */
@Serializable
data class CalibrationLevel(
    val level: Int,
    val answers: Int,
    val correct: Int,
    val rate: Double?,
    val flag: CalibrationFlag?,
) {
    init {
        require(level in 1..LEVELS) { "level is 1 to 3" }
        require(answers >= 0 && correct >= 0) { "counts are not negative" }
    }
}

@Serializable
data class CalibrationTopic(val topicId: Int, val name: String, val confidentWrong: Int)

/** `stats:calibration` output. */
@Serializable
data class Calibration(val hasData: Boolean, val levels: List<CalibrationLevel>, val topics: List<CalibrationTopic>) {
    init {
        require(levels.size == LEVELS) { "there are three levels" }
    }
}

@Serializable
enum class MaterialFocus {
    @SerialName("due")
    DUE,

    @SerialName("weak")
    WEAK,

    @SerialName("unseen")
    UNSEEN,

    @SerialName("review")
    REVIEW,
}

/** The progress on one material. */
@Serializable
data class MaterialStat(
    val materialId: Int,
    val title: String,
    val created: Int,
    val cards: Int,
    val questions: Int,
    val toReview: Int,
    val approved: Int,
    val discarded: Int,
    val studied: Int,
    val unseen: Int,
    val due: Int,
    val events: Int,
    val accuracy: Double?,
    val smallSample: Boolean,
    val focus: MaterialFocus?,
    val priority: Double,
    val suggested: Boolean,
)

/** `stats:materials` output. */
@Serializable
data class MaterialStats(val materials: List<MaterialStat>)
