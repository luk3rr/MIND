/*
 * Filename: TimeDtos.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_DAILY_GOAL_MIN = 600
private const val MIN_IDLE_SECONDS = 30
private const val MAX_IDLE_SECONDS = 600
private const val MAX_SESSIONS = 200
private const val MAX_INTERVAL_SECONDS = 24 * 60 * 60
private const val WEEK = 7
private const val MONTH = 30

/** Where the studied time came from. */
@Serializable
enum class TimeSource {
    @SerialName("cards")
    CARDS,

    @SerialName("practice")
    PRACTICE,

    @SerialName("reading")
    READING,

    @SerialName("manual")
    MANUAL,
}

/** The sources an interaction can report (the manual timer is never one). */
@Serializable
enum class ActivitySource {
    @SerialName("cards")
    CARDS,

    @SerialName("practice")
    PRACTICE,

    @SerialName("reading")
    READING,
}

@Serializable
enum class TimeStatus {
    @SerialName("idle")
    IDLE,

    @SerialName("running")
    RUNNING,

    @SerialName("paused")
    PAUSED,
}

@Serializable
enum class TimeMode {
    @SerialName("auto")
    AUTO,

    @SerialName("manual")
    MANUAL,
}

@Serializable
enum class PausedReason {
    @SerialName("manual")
    MANUAL,

    @SerialName("idle")
    IDLE,

    @SerialName("blur")
    BLUR,

    /** The person left the screen that was being counted, or went to study something else. */
    @SerialName("left")
    LEFT,
}

/** Seconds of the day by source. */
@Serializable
data class SecondsBySource(val cards: Int, val practice: Int, val reading: Int, val manual: Int) {
    init {
        require(cards >= 0 && practice >= 0 && reading >= 0 && manual >= 0) { "seconds are not negative" }
    }
}

/** What the study timer is doing; also what `time:changed` carries. */
@Serializable
data class TimeState(
    val status: TimeStatus,
    val mode: TimeMode?,
    val source: TimeSource?,
    val pausedReason: PausedReason?,
    val startedAt: String?,
    val activeSeconds: Int,
    val topicId: Int?,
    val materialId: Int?,
    val todaySeconds: Int,
    val goalMinutes: Int,
    val bySource: SecondsBySource,
    /** Time after the idle limit that was not counted and is offered to the person; `null` when there is none. */
    val missedSeconds: Int? = null,
) {
    init {
        require(activeSeconds >= 0 && todaySeconds >= 0 && goalMinutes >= 0) { "times are not negative" }
    }
}

/** `time:start` input. */
@Serializable
data class TimeStartInput(val workspaceId: Int, val topicId: Int? = null) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(topicId == null || topicId >= 1) { "topicId starts at 1" }
    }
}

/** `time:activity` input: an interaction in a study screen. */
@Serializable
data class TimeActivityInput(
    val workspaceId: Int,
    val source: ActivitySource,
    val itemId: Int? = null,
    val materialId: Int? = null,
) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(itemId == null || itemId >= 1) { "itemId starts at 1" }
        require(materialId == null || materialId >= 1) { "materialId starts at 1" }
    }
}

/** The settings of the timer; the limits are checked by the use case. */
@Serializable
data class TimeSettings(
    val dailyGoalMin: Int,
    val idleSeconds: Int,
    val autoEnabled: Boolean,
    /** The idle limit while reading, of this device. */
    val readingIdleSeconds: Int = 600,
) {
    init {
        require(dailyGoalMin in 0..MAX_DAILY_GOAL_MIN) { "dailyGoalMin is 0 to 600" }
        require(idleSeconds in MIN_IDLE_SECONDS..MAX_IDLE_SECONDS) { "idleSeconds is 30 to 600" }
    }
}

/** `time:saveSettings` input; the limits are checked by the use case, not by the schema. */
@Serializable
data class TimeSaveSettingsInput(
    val workspaceId: Int,
    val dailyGoalMin: Int? = null,
    val idleSeconds: Int? = null,
    val autoEnabled: Boolean? = null,
    val readingIdleSeconds: Int? = null,
) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
    }
}

/** A sign of the person on a book of the catalog, which may be read with no workspace open. */
@Serializable
data class BookActivityInput(val bookUid: String, val workspaceId: Int? = null)

/** The document being read: a material of the workspace [workspaceId], or the book [bookUid] of the catalog. */
@Serializable
data class DocumentTimeInput(val workspaceId: Int? = null, val materialId: Int? = null, val bookUid: String? = null) {
    init {
        require((bookUid == null) != (materialId == null)) { "a document is a material or a book" }
        require(materialId == null || (workspaceId != null && materialId >= 1 && workspaceId >= 1)) {
            "a material is of a workspace"
        }
    }
}

/** `time:stats` input: a week or a month. */
@Serializable
data class TimeStatsInput(val workspaceId: Int, val days: Int) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(days == WEEK || days == MONTH) { "days is 7 or 30" }
    }
}

@Serializable
data class BestDay(val day: String, val seconds: Int)

/** Seconds of one study day by source. */
@Serializable
data class DayTime(val day: String, val cards: Int, val practice: Int, val reading: Int, val manual: Int)

@Serializable
data class TopicTime(val topicId: Int?, val name: String?, val seconds: Int)

@Serializable
data class MaterialTime(
    /** `null` for a book of the catalog, which [bookUid] names. */
    val materialId: Int?,
    val title: String,
    val seconds: Int,
    val bookUid: String? = null,
)

/** `time:stats` output. */
@Serializable
data class TimeStats(
    val totalSeconds: Int,
    val avgPerDaySeconds: Int,
    val bestDay: BestDay?,
    val byDay: List<DayTime>,
    val byTopic: List<TopicTime>,
    val byMaterial: List<MaterialTime>,
)

/** `time:sessions` input: [limit] intervals, the newest first, after skipping [offset] of them. */
@Serializable
data class TimeSessionsInput(val workspaceId: Int, val limit: Int? = null, val offset: Int = 0) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(limit == null || limit in 1..MAX_SESSIONS) { "limit is 1 to 200" }
        require(offset >= 0) { "offset is not negative" }
    }
}

/** One closed session of studied time. */
@Serializable
data class SessionInfo(
    val id: Int,
    val startedAt: String,
    val endedAt: String,
    val seconds: Int,
    val source: TimeSource,
    val day: String,
    val topicName: String?,
    val materialTitle: String?,
    /** Set for the reading of a book of the catalog, whose ids are apart from the ones of the workspace. */
    val bookUid: String? = null,
)

@Serializable
data class SessionList(val sessions: List<SessionInfo>)

/** `time:editSession` input: how long an interval really lasted; its end moves, its start stays. */
@Serializable
data class TimeEditSessionInput(val workspaceId: Int, val id: Int, val seconds: Int, val ofBook: Boolean = false) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(id >= 1) { "id starts at 1" }
        require(seconds in 1..MAX_INTERVAL_SECONDS) { "seconds is 1 to 86400" }
    }
}

/** `time:deleteSession` input. */
@Serializable
data class TimeDeleteSessionInput(val workspaceId: Int, val id: Int, val ofBook: Boolean = false) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(id >= 1) { "id starts at 1" }
    }
}

/** `time:leave` input: the person left a study screen; [materialId] says which document when it was the reader. */
@Serializable
data class TimeLeaveInput(val workspaceId: Int, val source: ActivitySource, val materialId: Int? = null) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
    }
}
