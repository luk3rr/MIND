/*
 * Filename: collections/MemoryCollections.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.planning.MemoryPlanning
import com.luk3rr.mind.core.store.CollectionLinkRow
import com.luk3rr.mind.core.store.CollectionRow
import com.luk3rr.mind.core.store.CollectionRows
import com.luk3rr.mind.core.store.CollectionsStore
import com.luk3rr.mind.core.store.CollectionsWriter
import com.luk3rr.mind.core.store.StoreFactory

internal const val COLLECTIONS_MIGRATION = "c0"

/** A data folder whose collections database is kept in memory; a write that fails leaves it as it was. */
internal class MemoryCollections(val planning: MemoryPlanning = MemoryPlanning()) : StoreFactory by planning {
    var rows: CollectionRows? = null
    var applied = listOf(COLLECTIONS_MIGRATION)
    var failWrites = false
    var migrated = 0
    private var opened = 0

    val openStores: Int get() = opened

    override suspend fun collectionsExists(dataDir: String) = rows != null

    override suspend fun createCollections(dataDir: String, appliedAt: String) {
        rows = CollectionRows()
    }

    override suspend fun migrateCollections(dataDir: String, appliedAt: String) {
        migrated += 1
        applied = listOf(COLLECTIONS_MIGRATION)
    }

    override suspend fun openCollections(dataDir: String, writable: Boolean): CollectionsStore {
        opened += 1
        return Store(writable)
    }

    private inner class Store(private val writable: Boolean) : CollectionsStore {
        override suspend fun appliedMigrations() = applied

        override suspend fun rows() = checkNotNull(this@MemoryCollections.rows)

        override suspend fun <T> write(nowMs: Long, block: CollectionsWriter.() -> T): T {
            check(writable) { "read only" }
            val saved = this@MemoryCollections.rows
            return try {
                Writer().block().also { check(!failWrites) { "the disk is full" } }
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                this@MemoryCollections.rows = saved
                throw error
            }
        }

        override fun close() {
            opened -= 1
        }
    }

    private inner class Writer : CollectionsWriter {
        override fun rows() = checkNotNull(this@MemoryCollections.rows)

        override fun insertCollection(uid: String, name: String, createdAt: String) = change {
            copy(collections = collections + CollectionRow(uid, name, createdAt, deleted = false))
        }

        override fun renameCollection(uid: String, name: String) = edit(uid) { copy(name = name) }

        override fun deleteCollection(uid: String, deletedAt: String) = edit(uid) { copy(deleted = true) }

        override fun saveLink(collectionUid: String, workspaceUid: String, present: Boolean, at: String) = change {
            val others = links.filterNot { it.collectionUid == collectionUid && it.workspaceUid == workspaceUid }
            copy(links = others + CollectionLinkRow(collectionUid, workspaceUid, deleted = !present))
        }

        private fun edit(uid: String, block: CollectionRow.() -> CollectionRow) =
            change { copy(collections = collections.map { if (it.uid == uid) it.block() else it }) }

        private fun change(block: CollectionRows.() -> CollectionRows) {
            this@MemoryCollections.rows = rows().block()
        }
    }
}
