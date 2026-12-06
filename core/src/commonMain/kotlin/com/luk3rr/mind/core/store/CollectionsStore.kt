/*
 * Filename: store/CollectionsStore.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

import com.luk3rr.mind.core.collections.CollectionsCopies

/** A collection as it is stored, deleted ones included. */
data class CollectionRow(val uid: String, val name: String, val createdAt: String, val deleted: Boolean)

/** A workspace in a collection, by the identity of the workspace across devices; a deleted one was taken out. */
data class CollectionLinkRow(val collectionUid: String, val workspaceUid: String, val deleted: Boolean)

/** Everything `collections.db` holds. */
data class CollectionRows(
    val collections: List<CollectionRow> = emptyList(),
    val links: List<CollectionLinkRow> = emptyList(),
)

/** The identifier of the row that stands for a workspace in a collection: the same pair, the same row, everywhere. */
fun linkUid(collectionUid: String, workspaceUid: String): String = "$collectionUid:$workspaceUid"

/** The reads and writes a use case of the collections makes inside one transaction. */
interface CollectionsWriter {
    /** What the database holds, as this transaction sees it. */
    fun rows(): CollectionRows

    fun insertCollection(uid: String, name: String, createdAt: String)

    fun renameCollection(uid: String, name: String)

    /** Marks a collection as deleted; its links are marked by the caller. */
    fun deleteCollection(uid: String, deletedAt: String)

    /** Puts a workspace in a collection or takes it out: always the same row for the same pair. */
    fun saveLink(collectionUid: String, workspaceUid: String, present: Boolean, at: String)
}

/** The collections database, `collections.db`. */
interface CollectionsStore : AutoCloseable {
    suspend fun appliedMigrations(): List<String>

    suspend fun rows(): CollectionRows

    /**
     * Runs [block] in one transaction taken up front; anything it throws rolls the whole transaction back. [nowMs] is
     * the time noted for the changes. A store opened read-only refuses.
     */
    suspend fun <T> write(nowMs: Long, block: CollectionsWriter.() -> T): T
}

/** What the collections need from the files of a data folder. */
interface CollectionsFiles {
    /** Whether `<dataDir>/collections.db` exists. */
    suspend fun collectionsExists(dataDir: String): Boolean = false

    /** Creates `<dataDir>/collections.db` with every migration applied, recorded at [appliedAt]. */
    suspend fun createCollections(dataDir: String, appliedAt: String): Unit = error("not available here")

    /** Opens `<dataDir>/collections.db`, which must exist. */
    suspend fun openCollections(dataDir: String, writable: Boolean): CollectionsStore = error("not available here")

    /** Applies the migrations a collections database of an older version lacks, in place. */
    suspend fun migrateCollections(dataDir: String, appliedAt: String): Unit = error("not available here")

    /** The backups of the collections of a data folder, or `null` for stores that keep no files. */
    fun collectionsCopies(dataDir: String): CollectionsCopies? = null
}
