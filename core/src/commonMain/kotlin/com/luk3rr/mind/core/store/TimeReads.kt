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
    /** The book of the catalog being read; such an interval is kept in the catalog, not in a workspace. */
    val bookUid: String? = null,
)

/** Where the intervals of the timer are written: a workspace, or the catalog of books. */
interface SessionWriter {
    /** Adds an interval of studied time and returns its id. */
    fun insertSession(row: NewSession): Long

    /** Sets when an interval ended and how many seconds it lasted. */
    fun updateSession(id: Long, endedAt: String, seconds: Int)
}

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

    /** Seconds of reading of a material on a study day, leaving out the interval [excludingId] that is still open. */
    suspend fun materialSeconds(day: String, materialId: Int, excludingId: Long?): Int

    suspend fun topicExists(id: Int): Boolean

    /** The topic of an item, or `null` when it has none or the item does not exist. */
    suspend fun topicOfItem(itemId: Int): Int?

    suspend fun materialExists(id: Int): Boolean

    /** When an interval that was not deleted started, or `null` when there is none. */
    suspend fun sessionStart(id: Int): String?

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

    override suspend fun materialSeconds(day: String, materialId: Int, excludingId: Long?) = 0

    override suspend fun topicExists(id: Int) = false

    override suspend fun topicOfItem(itemId: Int): Int? = null

    override suspend fun materialExists(id: Int) = false

    override suspend fun sessionStart(id: Int): String? = null

    override suspend fun sessions(limit: Int) = emptyList<SessionRow>()

    override suspend fun secondsPerDay(firstDay: String) = emptyList<DayTotal>()

    override suspend fun secondsByTopic(firstDay: String) = emptyList<TopicTotal>()

    override suspend fun secondsByMaterial(firstDay: String) = emptyList<MaterialTotal>()
}
