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
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.data.app.AppDatabase
import com.luk3rr.mind.data.workspace.WorkspaceDatabase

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

/** `workspace.db` over a SQLDelight driver. */
class SqlWorkspaceStore(private val driver: SqlDriver) : WorkspaceStore {
    private val database = WorkspaceDatabase(driver)

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override suspend fun items(): List<ItemRow> = database.itemQueries.catalog {
            id,
            kind,
            subtype,
            payloadJson,
            status,
            topicId,
            topicName,
            materialId,
            materialTitle,
            edited,
            createdAt,
            origin,
            sourceTitle,
            sourcePage,
            hasPdf,
        ->
        ItemRow(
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
    }.executeAsList()

    override suspend fun cardState(itemId: Int): CardScheduleRow? =
        database.cardStateQueries.selectByItem(itemId.toLong()) { id, fsrsJson, due, state, reps, lapses, _ ->
            CardScheduleRow(id.toInt(), fsrsJson, due, state.toInt(), reps.toInt(), lapses.toInt())
        }.executeAsOneOrNull()

    override fun close() = driver.close()
}
