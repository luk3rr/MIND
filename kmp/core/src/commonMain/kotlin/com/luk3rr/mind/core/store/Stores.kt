/*
 * Filename: Stores.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A row of the `workspace` table of `app.db`. */
data class WorkspaceRow(val id: Int, val name: String, val folder: String, val createdAt: String)

/** An item of `workspace.db` joined with what the catalog shows (topic, material, PDF origin). */
data class ItemRow(
    val id: Int,
    val kind: String,
    val subtype: String,
    val payloadJson: String,
    val status: String,
    val topicId: Int?,
    val topic: String?,
    val materialId: Int?,
    val material: String?,
    val edited: Boolean,
    val createdAt: String,
    val origin: String,
    val sourceTitle: String,
    val sourcePage: Int?,
    val hasPdf: Boolean,
)

/** The stored scheduling state of a card (`card_state`). */
data class CardScheduleRow(
    val itemId: Int,
    val fsrsJson: String,
    val due: String,
    val state: Int,
    val reps: Int,
    val lapses: Int,
)

/** Read access to the global database `app.db`. */
interface AppStore : AutoCloseable {
    suspend fun workspaces(): List<WorkspaceRow>

    /** The ids recorded in `_migrations`, sorted. */
    suspend fun appliedMigrations(): List<String>
}

/** Read access to one `workspace.db`. */
interface WorkspaceStore : AutoCloseable {
    suspend fun appliedMigrations(): List<String>

    /** Every item in the order and with the joins of the TypeScript `catalog()`. */
    suspend fun items(): List<ItemRow>

    suspend fun cardState(itemId: Int): CardScheduleRow?

    /** One item, or `null`; the text is not shortened. */
    suspend fun item(id: Int): ItemRow?

    /** The `meta` table: the settings of the workspace. */
    suspend fun meta(): Map<String, String>
}

/** Opens the stores of a data folder; the platform modules implement it. */
interface StoreFactory {
    /** Opens `<dataDir>/app.db` read-only; fails with an exception when the file is missing. */
    suspend fun openApp(dataDir: String): AppStore

    /** Opens `<dataDir>/workspaces/<folder>/workspace.db` read-only. */
    suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore

    /** Whether the file of that workspace exists. */
    suspend fun workspaceExists(dataDir: String, folder: String): Boolean

    /** The text of `<dataDir>/.mind-writer.lock`, or `null` when there is none. */
    suspend fun writerLockText(dataDir: String): String?

    /** Whether a process with that id is running; platforms that cannot tell answer `false`. */
    fun processAlive(pid: Int): Boolean
}

/** The migration ids the app understands, from the shared SQL files of the TypeScript core. */
data class KnownMigrations(val app: List<String>, val workspace: List<String>)
