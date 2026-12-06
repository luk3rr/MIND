/*
 * Filename: SqlCollectionsStore.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.CollectionLinkRow
import com.luk3rr.mind.core.store.CollectionRow
import com.luk3rr.mind.core.store.CollectionRows
import com.luk3rr.mind.core.store.CollectionsStore
import com.luk3rr.mind.core.store.CollectionsWriter
import com.luk3rr.mind.core.store.linkUid
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What `collections.db` holds. */
internal fun SqlDriver.collectionRows(): CollectionRows = CollectionRows(
    rows("SELECT uid, name, created_at, deleted_at FROM collection ORDER BY uid") {
        with(Columns(it)) {
            CollectionRow(checkNotNull(text()), checkNotNull(text()), checkNotNull(text()), deleted = text() != null)
        }
    },
    rows("SELECT collection_uid, workspace_uid, deleted_at FROM collection_workspace ORDER BY uid") {
        with(Columns(it)) {
            CollectionLinkRow(checkNotNull(text()), checkNotNull(text()), deleted = text() != null)
        }
    },
)

/**
 * `collections.db` over one connection. Rows are only inserted and updated: the database refuses to remove them, and
 * its triggers note every change.
 */
internal class SqlCollectionsStore(
    private val driver: SqlDriver,
    /** Who the changes of this connection are written by; a read-only connection has none. */
    private val device: String? = null,
    /** Told after each write that was committed. */
    private val onWritten: () -> Unit = {},
) : CollectionsStore {
    private val lock = Mutex()
    private val transacter = object : TransacterImpl(driver) {}

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override suspend fun rows(): CollectionRows = lock.withLock { driver.collectionRows() }

    override suspend fun <T> write(nowMs: Long, block: CollectionsWriter.() -> T): T = lock.withLock {
        transacter.transactionWithResult {
            driver.run("UPDATE writer SET now_ms = ?", listOf(nowMs))
            device?.let { driver.run("UPDATE writer SET device = ?", listOf(it)) }
            SqlCollectionsWriter(driver).block()
        }.also { onWritten() }
    }

    override fun close() = driver.close()
}

private class SqlCollectionsWriter(private val driver: SqlDriver) : CollectionsWriter {
    override fun rows() = driver.collectionRows()

    override fun insertCollection(uid: String, name: String, createdAt: String) {
        driver.run("INSERT INTO collection (uid, name, created_at) VALUES (?, ?, ?)", listOf(uid, name, createdAt))
    }

    override fun renameCollection(uid: String, name: String) {
        driver.run("UPDATE collection SET name = ? WHERE uid = ?", listOf(name, uid))
    }

    override fun deleteCollection(uid: String, deletedAt: String) {
        driver.run("UPDATE collection SET deleted_at = ? WHERE uid = ?", listOf(deletedAt, uid))
    }

    override fun saveLink(collectionUid: String, workspaceUid: String, present: Boolean, at: String) {
        driver.run(
            "INSERT INTO collection_workspace (uid, collection_uid, workspace_uid, created_at, deleted_at) " +
                "VALUES (?, ?, ?, ?, ?) ON CONFLICT (uid) DO UPDATE SET deleted_at = excluded.deleted_at",
            listOf(linkUid(collectionUid, workspaceUid), collectionUid, workspaceUid, at, at.takeUnless { present }),
        )
    }
}
