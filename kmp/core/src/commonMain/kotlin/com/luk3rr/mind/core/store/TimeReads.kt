/*
 * Filename: TimeReads.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A row of `study_session` to insert: one interval of studied time. */
data class NewSession(
    val startedAt: String,
    val endedAt: String,
    val seconds: Int,
    val source: String,
    val day: String,
    val materialId: Int?,
    val topicId: Int?,
)

/** One interval of studied time, with the names of its topic and material when they still exist. */
data class SessionRow(
    val id: Int,
    val startedAt: String,
    val endedAt: String,
    val seconds: Int,
    val source: String,
    val day: String,
    val topicName: String?,
    val materialTitle: String?,
)

/** Seconds studied on one study day from one source. */
data class DayTotal(val day: String, val source: String, val seconds: Int)

/** Seconds studied on a topic; [topicId] and [name] are `null` for time without a topic. */
data class TopicTotal(val topicId: Int?, val name: String?, val seconds: Int)

/** Seconds studied reading a material. */
data class MaterialTotal(val materialId: Int, val title: String, val seconds: Int)

/** The reads the study timer and its reports are made of. */
interface TimeReads {
    /** Seconds of a study day by source, leaving out the interval [excludingId] that is still open. */
    suspend fun daySeconds(day: String, excludingId: Long?): Map<String, Int>

    suspend fun topicExists(id: Int): Boolean

    /** The topic of an item, or `null` when it has none or the item does not exist. */
    suspend fun topicOfItem(itemId: Int): Int?

    suspend fun materialExists(id: Int): Boolean

    suspend fun sessionExists(id: Int): Boolean

    /** The most recent intervals, newest first. */
    suspend fun sessions(limit: Int): List<SessionRow>

    /** Seconds by study day and source from [firstDay] on. */
    suspend fun secondsPerDay(firstDay: String): List<DayTotal>

    /** Seconds by topic from [firstDay] on, by topic id (time without a topic first). */
    suspend fun secondsByTopic(firstDay: String): List<TopicTotal>

    /** Seconds by material from [firstDay] on, by material id. */
    suspend fun secondsByMaterial(firstDay: String): List<MaterialTotal>
}

/** Reads that find nothing, for stores that do not hold time data (tests of other features). */
object EmptyTimeReads : TimeReads {
    override suspend fun daySeconds(day: String, excludingId: Long?) = emptyMap<String, Int>()

    override suspend fun topicExists(id: Int) = false

    override suspend fun topicOfItem(itemId: Int): Int? = null

    override suspend fun materialExists(id: Int) = false

    override suspend fun sessionExists(id: Int) = false

    override suspend fun sessions(limit: Int) = emptyList<SessionRow>()

    override suspend fun secondsPerDay(firstDay: String) = emptyList<DayTotal>()

    override suspend fun secondsByTopic(firstDay: String) = emptyList<TopicTotal>()

    override suspend fun secondsByMaterial(firstDay: String) = emptyList<MaterialTotal>()
}
