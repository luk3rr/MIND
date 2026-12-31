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
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.data.exchange.COLLECTIONS_RULES
import com.luk3rr.mind.data.exchange.RowExchange
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where a collection joined into another went: the last of the chain, for a ring the smallest identifier of it. */
private fun joinedInto(uid: String, into: Map<String, String>): String {
    val path = mutableListOf(uid)
    var next = into[uid]
    while (next != null && next !in path) {
        path += next
        next = into[next]
    }
    return if (next == null) path.last() else path.subList(path.indexOf(next), path.size).min()
}

private fun SqlDriver.joins(): Map<String, String> =
    rows("SELECT uid, merged_into FROM collection WHERE merged_into IS NOT NULL") {
        with(Columns(it)) { checkNotNull(text()) to checkNotNull(text()) }
    }.toMap()

/**
 * What `collections.db` holds. A collection that was joined into another is deleted, and what was put in it counts
 * as put in the one it went into (once, when both had it).
 */
internal fun SqlDriver.collectionRows(): CollectionRows {
    val into = mutableMapOf<String, String>()
    val collections = rows("SELECT uid, name, created_at, deleted_at, merged_into FROM collection ORDER BY uid") {
        with(Columns(it)) {
            val uid = checkNotNull(text())
            val row = CollectionRow(uid, checkNotNull(text()), checkNotNull(text()), deleted = text() != null)
            text()?.let { target -> into[uid] = target }
            row
        }
    }
    val links = rows(
        "SELECT collection_uid, workspace_uid, deleted_at FROM collection_workspace ORDER BY uid",
    ) {
        with(Columns(it)) {
            CollectionLinkRow(joinedInto(checkNotNull(text()), into), checkNotNull(text()), deleted = text() != null)
        }
    }
    val merged = links.groupBy { it.collectionUid to it.workspaceUid }
        .map { (_, same) -> same.firstOrNull { !it.deleted } ?: same.first() }
    return CollectionRows(collections, merged)
}

/**
 * `collections.db` over one connection. Rows are only inserted and updated: the database refuses to remove them, and
 * its triggers note every change.
 */
internal class SqlCollectionsStore(
    private val driver: SqlDriver,
    /** Who and when the changes of this connection are; a read-only connection has none and cannot exchange. */
    private val writer: ChangeWriter? = null,
    /** Keeps a copy of the database before an exchange replaces something, under a name made from the time given. */
    private val keepCopy: (String) -> Unit = {},
    /** Told after each write that was committed. */
    private val onWritten: () -> Unit = {},
) : CollectionsStore,
    ExchangingStore {
    private val lock = Mutex()
    private val transacter = object : TransacterImpl(driver) {}

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override suspend fun rows(): CollectionRows = lock.withLock { driver.collectionRows() }

    override suspend fun <T> write(nowMs: Long, block: CollectionsWriter.() -> T): T = lock.withLock {
        transacter.transactionWithResult {
            driver.run("UPDATE writer SET now_ms = ?", listOf(nowMs))
            writer?.let { driver.run("UPDATE writer SET device = ?", listOf(it.device)) }
            SqlCollectionsWriter(driver).block()
        }.also { onWritten() }
    }

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T = lock.withLock {
        val who = checkNotNull(writer) { "an exchange needs to know who writes" }
        block(RowExchange(driver, COLLECTIONS_RULES, who, keepCopy))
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
        if (!present) takeOutOfJoined(collectionUid, workspaceUid, at)
    }

    /**
     * What was put in a collection that was joined into [collectionUid] counts as put in it, so taking the workspace
     * out marks those rows too.
     */
    private fun takeOutOfJoined(collectionUid: String, workspaceUid: String, at: String) {
        val into = driver.joins()
        if (into.isEmpty()) return
        driver.rows(
            "SELECT collection_uid FROM collection_workspace WHERE workspace_uid = ? AND deleted_at IS NULL",
            listOf(workspaceUid),
        ) { with(Columns(it)) { checkNotNull(text()) } }
            .filter { joinedInto(it, into) == collectionUid }
            .forEach {
                driver.run(
                    "UPDATE collection_workspace SET deleted_at = ? WHERE uid = ?",
                    listOf(at, linkUid(it, workspaceUid)),
                )
            }
    }
}
