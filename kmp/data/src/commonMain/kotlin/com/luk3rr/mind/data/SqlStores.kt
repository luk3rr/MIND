/*
 * Filename: SqlStores.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.ReviewLogRow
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

/**
 * `workspace.db` over a SQLDelight driver. One connection is shared by every call, so each call takes the
 * [lock]: statements of two coroutines never interleave on it.
 */
class SqlWorkspaceStore(private val driver: SqlDriver, private val lock: Mutex = Mutex()) : WorkspaceStore {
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
