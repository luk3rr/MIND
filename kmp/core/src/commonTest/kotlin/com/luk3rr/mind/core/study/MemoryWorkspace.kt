/*
 * Filename: MemoryWorkspace.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.DayTotal
import com.luk3rr.mind.core.store.EmptyStatsReads
import com.luk3rr.mind.core.store.EmptyStudyReads
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.MaterialTotal
import com.luk3rr.mind.core.store.NewSession
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.store.SessionRow
import com.luk3rr.mind.core.store.StatsReads
import com.luk3rr.mind.core.store.StudyReads
import com.luk3rr.mind.core.store.TimeReads
import com.luk3rr.mind.core.store.TopicTotal
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore

/** A workspace kept in memory: a write that throws leaves everything as it was, like a transaction. */
internal class MemoryWorkspace(
    items: List<ItemRow> = emptyList(),
    states: List<CardScheduleRow> = emptyList(),
    var settings: Map<String, String> = emptyMap(),
    reads: StudyReads = EmptyStudyReads,
    stats: StatsReads = EmptyStatsReads,
) : WritableWorkspaceStore,
    StudyReads by reads,
    StatsReads by stats,
    TimeReads {
    /** An interval of studied time kept in memory. */
    data class Interval(
        val id: Long,
        val row: NewSession,
        val endedAt: String = row.endedAt,
        val seconds: Int = row.seconds,
    )

    var intervals: List<Interval> = emptyList()
    var topics: Map<Int, String> = emptyMap()
    var materials: Map<Int, String> = emptyMap()
    var itemTopics: Map<Int, Int> = emptyMap()
    private var nextSession = 1L

    private val rows = items.toMutableList()
    var states: Map<Int, CardScheduleRow> = states.associateBy { it.itemId }
    var reviews: List<ReviewLogRow> = emptyList()
    var updatedAt: Map<Int, String> = emptyMap()
    private var nextId = 1L

    override suspend fun appliedMigrations(): List<String> = emptyList()

    override suspend fun items(): List<ItemRow> = rows

    override suspend fun cardState(itemId: Int): CardScheduleRow? = states[itemId]

    override suspend fun item(id: Int): ItemRow? = rows.firstOrNull { it.id == id }

    override suspend fun meta(): Map<String, String> = settings

    override suspend fun daySeconds(day: String, excludingId: Long?): Map<String, Int> =
        intervals.filter { it.row.day == day && it.id != excludingId }
            .groupBy { it.row.source }.mapValues { (_, list) -> list.sumOf { it.seconds } }

    override suspend fun topicExists(id: Int) = id in topics

    override suspend fun topicOfItem(itemId: Int): Int? = itemTopics[itemId]

    override suspend fun materialExists(id: Int) = id in materials

    override suspend fun sessionExists(id: Int) = intervals.any { it.id == id.toLong() }

    override suspend fun sessions(limit: Int): List<SessionRow> = intervals.sortedByDescending {
        it.id
    }.take(limit).map {
        SessionRow(
            it.id.toInt(),
            it.row.startedAt,
            it.endedAt,
            it.seconds,
            it.row.source,
            it.row.day,
            it.row.topicId?.let(topics::get),
            it.row.materialId?.let(materials::get),
        )
    }

    override suspend fun secondsPerDay(firstDay: String): List<DayTotal> =
        intervals.filter { it.row.day >= firstDay }.groupBy { it.row.day to it.row.source }
            .map { (key, list) -> DayTotal(key.first, key.second, list.sumOf { it.seconds }) }
            .sortedWith(compareBy({ it.day }, { it.source }))

    override suspend fun secondsByTopic(firstDay: String): List<TopicTotal> =
        intervals.filter { it.row.day >= firstDay }.groupBy { it.row.topicId }
            .map { (id, list) -> TopicTotal(id, id?.let(topics::get), list.sumOf { it.seconds }) }
            .sortedBy { it.topicId ?: Int.MIN_VALUE }

    override suspend fun secondsByMaterial(firstDay: String): List<MaterialTotal> =
        intervals.filter { it.row.day >= firstDay && it.row.materialId in materials }.groupBy { it.row.materialId }
            .map { (id, list) -> MaterialTotal(checkNotNull(id), materials.getValue(id), list.sumOf { it.seconds }) }
            .sortedBy { it.materialId }

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T {
        val savedIntervals = intervals
        val savedNextSession = nextSession
        val savedStates = states
        val savedReviews = reviews
        val savedSettings = settings
        val savedUpdated = updatedAt
        val savedId = nextId
        return try {
            Writer().block()
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            intervals = savedIntervals
            nextSession = savedNextSession
            states = savedStates
            reviews = savedReviews
            settings = savedSettings
            updatedAt = savedUpdated
            nextId = savedId
            throw error
        }
    }

    override fun close() = Unit

    private inner class Writer : WorkspaceWriter {
        override fun saveCardState(row: CardScheduleRow, updatedAt: String) {
            states = states + (row.itemId to row)
            this@MemoryWorkspace.updatedAt = this@MemoryWorkspace.updatedAt + (row.itemId to updatedAt)
        }

        override fun addReview(entry: ReviewLogRow) {
            reviews = reviews + entry.copy(id = nextId++)
        }

        override fun lastReview(): ReviewLogRow? = reviews.maxByOrNull { it.id ?: 0L }

        override fun restoreCardState(row: CardScheduleRow) {
            states = states + (row.itemId to row)
        }

        override fun deleteCardState(itemId: Int) {
            states = states - itemId
        }

        override fun deleteReview(id: Long) {
            reviews = reviews.filterNot { it.id == id }
        }

        override fun saveMeta(key: String, value: String) {
            settings = settings + (key to value)
        }

        override fun insertSession(row: NewSession): Long {
            val id = nextSession++
            intervals = intervals + Interval(id, row)
            return id
        }

        override fun updateSession(id: Long, endedAt: String, seconds: Int) {
            intervals = intervals.map { if (it.id == id) it.copy(endedAt = endedAt, seconds = seconds) else it }
        }

        override fun deleteSession(id: Long) {
            intervals = intervals.filterNot { it.id == id }
        }
    }
}

internal fun cardItem(id: Int, kind: String = "card", status: String = "approved") = ItemRow(
    id = id,
    kind = kind,
    subtype = "qa",
    payloadJson = """{"front":"Q$id","back":"A$id"}""",
    status = status,
    topicId = null,
    topic = null,
    materialId = null,
    material = null,
    edited = false,
    createdAt = "2026-01-01T00:00:00.000Z",
    origin = "generated",
    sourceTitle = "Notes",
    sourcePage = 1,
    hasPdf = false,
)
