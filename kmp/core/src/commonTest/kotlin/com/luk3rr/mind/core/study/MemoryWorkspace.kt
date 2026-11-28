/*
 * Filename: MemoryWorkspace.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.EmptyStudyReads
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.store.StudyReads
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore

/** A workspace kept in memory: a write that throws leaves everything as it was, like a transaction. */
internal class MemoryWorkspace(
    items: List<ItemRow> = emptyList(),
    states: List<CardScheduleRow> = emptyList(),
    var settings: Map<String, String> = emptyMap(),
    reads: StudyReads = EmptyStudyReads,
) : WritableWorkspaceStore,
    StudyReads by reads {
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

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T {
        val savedStates = states
        val savedReviews = reviews
        val savedSettings = settings
        val savedUpdated = updatedAt
        val savedId = nextId
        return try {
            Writer().block()
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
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
