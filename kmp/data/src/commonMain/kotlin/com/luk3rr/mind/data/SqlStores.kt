/*
 * Filename: SqlStores.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.DayReviews
import com.luk3rr.mind.core.store.FacetCounts
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.LibraryCounts
import com.luk3rr.mind.core.store.NamedCount
import com.luk3rr.mind.core.store.QueueCounts
import com.luk3rr.mind.core.store.QueueRow
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.store.StudyReads
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.data.app.AppDatabase
import com.luk3rr.mind.data.workspace.WorkspaceDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** `app.db` over a SQLDelight driver. */
class SqlAppStore(private val driver: SqlDriver) : AppStore {
    private val database = AppDatabase(driver)

    override suspend fun workspaces(): List<WorkspaceRow> =
        database.workspaceQueries.selectAll { id, name, _, folder, createdAt ->
            WorkspaceRow(id.toInt(), name, folder, createdAt)
        }.executeAsList()

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override fun close() = driver.close()
}

/** One row of the item catalog query, as the core wants it. */
@Suppress("LongParameterList")
private fun itemRow(
    id: Long,
    kind: String,
    subtype: String,
    payloadJson: String,
    status: String,
    topicId: Long?,
    topicName: String?,
    materialId: Long?,
    materialTitle: String?,
    edited: Long,
    createdAt: String,
    origin: String,
    sourceTitle: String,
    sourcePage: Long?,
    hasPdf: Long,
) = ItemRow(
    id = id.toInt(),
    kind = kind,
    subtype = subtype,
    payloadJson = payloadJson,
    status = status,
    topicId = topicId?.toInt(),
    topic = topicName,
    materialId = materialId?.toInt(),
    material = materialTitle,
    edited = edited != 0L,
    createdAt = createdAt,
    origin = origin,
    sourceTitle = sourceTitle,
    sourcePage = sourcePage?.toInt(),
    hasPdf = hasPdf != 0L,
)

/** The reads of the study queue, the counts and the summary over a workspace database. */
internal class SqlStudyReads(private val database: WorkspaceDatabase, private val lock: Mutex) : StudyReads {
    private fun queueRow(itemId: Long, topicId: Long?, materialId: Long?) =
        QueueRow(itemId.toInt(), topicId?.toInt(), materialId?.toInt())

    override suspend fun dueLearning(cutoff: String, filter: CardFilter, limit: Int): List<QueueRow> = lock.withLock {
        database.queueQueries.dueLearning(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
            cutoff,
            limit.toLong(),
            ::queueRow,
        ).executeAsList()
    }

    override suspend fun dueReview(cutoff: String, filter: CardFilter, limit: Int): List<QueueRow> = lock.withLock {
        database.queueQueries.dueReview(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
            cutoff,
            limit.toLong(),
            ::queueRow,
        ).executeAsList()
    }

    override suspend fun unseen(filter: CardFilter, limit: Int): List<QueueRow> = lock.withLock {
        database.queueQueries.unseen(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
            limit.toLong(),
            ::queueRow,
        ).executeAsList()
    }

    override suspend fun queueCounts(learningCutoff: String, reviewCutoff: String, filter: CardFilter): QueueCounts =
        lock.withLock {
            val queries = database.queueQueries
            val topic = filter.topicId?.toLong()
            val material = filter.materialId?.toLong()
            QueueCounts(
                learning = queries.countLearning(
                    topic,
                    filter.subtype,
                    material,
                    learningCutoff,
                ).executeAsOne().toInt(),
                review = queries.countReview(topic, filter.subtype, material, reviewCutoff).executeAsOne().toInt(),
                unseen = queries.countUnseen(topic, filter.subtype, material).executeAsOne().toInt(),
            )
        }

    override suspend fun waitingDue(after: String, until: String, filter: CardFilter): List<String> = lock.withLock {
        database.queueQueries.waitingDue(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
            after,
            until,
        ).executeAsList()
    }

    override suspend fun dayReviews(day: String): DayReviews = lock.withLock {
        DayReviews(
            reviewed = database.queueQueries.reviewedOn(day).executeAsOne().toInt(),
            newStudied = database.queueQueries.newStudiedOn(day).executeAsOne().toInt(),
        )
    }

    override suspend fun facets(): FacetCounts = lock.withLock {
        val queries = database.queueQueries
        FacetCounts(
            topics = queries.facetTopics { id, name, total ->
                NamedCount(id.toInt(), name, total.toInt())
            }.executeAsList(),
            materials = queries.facetMaterials { id, title, total ->
                NamedCount(id.toInt(), title, total.toInt())
            }.executeAsList(),
            subtypes = queries.facetSubtypes { subtype, total ->
                NamedCount(null, subtype, total.toInt())
            }.executeAsList(),
            cards = queries.countApproved("card").executeAsOne().toInt(),
            questions = queries.countApproved("question").executeAsOne().toInt(),
        )
    }

    override suspend fun libraryCounts(now: String): LibraryCounts = lock.withLock {
        LibraryCounts(
            materials = database.queueQueries.countMaterials().executeAsOne().toInt(),
            cards = database.queueQueries.countApproved("card").executeAsOne().toInt(),
            questions = database.queueQueries.countApproved("question").executeAsOne().toInt(),
            pendingFeedback = database.attemptQueries.pendingFeedback(now).executeAsOne().toInt(),
        )
    }
}

/**
 * `workspace.db` over a SQLDelight driver. One connection is shared by every call, so each call takes the
 * [lock]: statements of two coroutines never interleave on it.
 */
class SqlWorkspaceStore(private val driver: SqlDriver, private val lock: Mutex = Mutex()) :
    WorkspaceStore,
    StudyReads by SqlStudyReads(WorkspaceDatabase(driver), lock) {
    internal val database = WorkspaceDatabase(driver)

    override suspend fun appliedMigrations(): List<String> = lock.withLock { driver.appliedMigrationIds() }

    override suspend fun items(): List<ItemRow> =
        lock.withLock { database.itemQueries.catalog(::itemRow).executeAsList() }

    override suspend fun item(id: Int): ItemRow? =
        lock.withLock { database.itemQueries.catalogById(id.toLong(), ::itemRow).executeAsOneOrNull() }

    override suspend fun meta(): Map<String, String> =
        lock.withLock { database.metaQueries.selectAll { key, value -> key to value }.executeAsList().toMap() }

    override suspend fun cardState(itemId: Int): CardScheduleRow? = lock.withLock {
        database.cardStateQueries.selectByItem(itemId.toLong()) { id, fsrsJson, due, state, reps, lapses, _ ->
            CardScheduleRow(id.toInt(), fsrsJson, due, state.toInt(), reps.toInt(), lapses.toInt())
        }.executeAsOneOrNull()
    }

    override fun close() = driver.close()
}

/** The same store over a connection that may write; reading and writing share one lock. */
class SqlWritableWorkspaceStore private constructor(
    private val driver: SqlDriver,
    private val lock: Mutex,
    private val reader: SqlWorkspaceStore,
) : WritableWorkspaceStore,
    WorkspaceStore by reader {
    constructor(driver: SqlDriver, lock: Mutex = Mutex()) : this(driver, lock, SqlWorkspaceStore(driver, lock))

    internal val database: WorkspaceDatabase get() = reader.database

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T = lock.withLock {
        reader.database.transactionWithResult { SqlWorkspaceWriter(reader.database).block() }
    }

    override fun close() = driver.close()
}

private class SqlWorkspaceWriter(private val database: WorkspaceDatabase) : WorkspaceWriter {
    override fun saveCardState(row: CardScheduleRow, updatedAt: String) {
        database.cardStateQueries.upsert(
            row.itemId.toLong(),
            row.fsrsJson,
            row.due,
            row.state.toLong(),
            row.reps.toLong(),
            row.lapses.toLong(),
            updatedAt,
        )
    }

    override fun lastReview(): ReviewLogRow? = database.reviewLogQueries.selectLast {
            id,
            itemId,
            rating,
            reviewedAt,
            previous,
            duration,
            day,
        ->
        ReviewLogRow(itemId.toInt(), rating.toInt(), reviewedAt, previous, duration, day, id)
    }.executeAsOneOrNull()

    override fun restoreCardState(row: CardScheduleRow) {
        database.cardStateQueries.restore(
            row.fsrsJson,
            row.due,
            row.state.toLong(),
            row.reps.toLong(),
            row.lapses.toLong(),
            row.itemId.toLong(),
        )
    }

    override fun deleteCardState(itemId: Int) {
        database.cardStateQueries.deleteByItem(itemId.toLong())
    }

    override fun deleteReview(id: Long) {
        database.reviewLogQueries.deleteById(id)
    }

    override fun saveMeta(key: String, value: String) {
        database.metaQueries.upsert(key, value)
    }

    override fun addReview(entry: ReviewLogRow) {
        database.reviewLogQueries.insert(
            entry.itemId.toLong(),
            entry.rating.toLong(),
            entry.reviewedAt,
            entry.previousStateJson,
            entry.durationMs,
            entry.day,
        )
    }
}
