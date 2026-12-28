/*
 * Filename: Stores.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

import com.luk3rr.mind.core.sync.WriteSignal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** The `meta` key of the identity of a workspace across devices. */
const val WORKSPACE_SYNC_ID_KEY: String = "sync.workspace_id"

/** A row of the `workspace` table of `app.db`. */
data class WorkspaceRow(
    val id: Int,
    val name: String,
    val folder: String,
    val createdAt: String,
    /** When it was archived; `null` for one in use. */
    val archivedAt: String? = null,
)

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

/** One line of the review log: a rating given to a card, with the state it had before. */
data class ReviewLogRow(
    val itemId: Int,
    val rating: Int,
    val reviewedAt: String,
    val previousStateJson: String?,
    val durationMs: Long?,
    val day: String,
    /** The id the database gave the line; `null` for a line that is not saved yet. */
    val id: Long? = null,
)

/** Read access to the global database `app.db`. */
interface AppStore :
    SettingsReads,
    AutoCloseable {
    suspend fun workspaces(): List<WorkspaceRow>

    /** Whether a workspace other than [exceptId] already has this case-insensitive name key. */
    suspend fun nameKeyTaken(key: String, exceptId: Int?): Boolean

    /** The ids recorded in `_migrations`, sorted. */
    suspend fun appliedMigrations(): List<String>
}

/** Read access to one `workspace.db`. */
interface WorkspaceStore :
    StudyReads,
    TimeReads,
    StatsReads,
    PracticeReads,
    PretestReads,
    NotebookReads,
    TopicReads,
    LibraryReads,
    ReviewReads,
    AuthoringReads,
    ImageReads,
    ImportReads,
    GenerationReads,
    ChatReads,
    AutoCloseable {
    suspend fun appliedMigrations(): List<String>

    /** Every item in the order and with the joins the item catalog needs. */
    suspend fun items(): List<ItemRow>

    suspend fun cardState(itemId: Int): CardScheduleRow?

    /** One item, or `null`; the text is not shortened. */
    suspend fun item(id: Int): ItemRow?

    /** The identifier a material has on every device, or `null` when there is no such material. */
    suspend fun materialUid(materialId: Int): String?

    /** The `meta` table: the settings of the workspace. */
    suspend fun meta(): Map<String, String>
}

/** The writes a use case can make inside one transaction; every call is plain, synchronous SQL. */
interface WorkspaceWriter :
    AttemptWriter,
    PretestWriter,
    NotebookWriter,
    TopicWriter,
    LibraryWriter,
    ReviewWriter,
    AuthoringWriter,
    ImageWriter,
    MaterialImportWriter,
    AnalysisWriter,
    GenerationWriter,
    ChatWriter {
    /** Inserts the stored scheduling state of a card, or replaces the one it already has. */
    fun saveCardState(row: CardScheduleRow, updatedAt: String)

    /** Appends a line to the review log. */
    fun addReview(entry: ReviewLogRow)

    /** The review made on this device latest in time, or `null` when there is none. */
    fun lastReview(): ReviewLogRow?

    /** Whether the card of [review] was reviewed after it, which only another device can have done. */
    fun reviewedLater(review: ReviewLogRow): Boolean

    /** Puts a card back to a state it had, changing nothing but the schedule (not the update time). */
    fun restoreCardState(row: CardScheduleRow)

    /** Removes the stored state of a card, so it is new again. */
    fun deleteCardState(itemId: Int)

    /** Removes one line of the review log. */
    fun deleteReview(id: Long)

    /** Sets a setting of the workspace (a row of `meta`), replacing the one it already has. */
    fun saveMeta(key: String, value: String)

    /** Adds an interval of studied time and returns its id. */
    fun insertSession(row: NewSession): Long

    /** Sets when an interval ended and how many seconds it lasted. */
    fun updateSession(id: Long, endedAt: String, seconds: Int)

    /** Removes an interval of studied time. */
    fun deleteSession(id: Long)
}

/** The writes of the registry of workspaces in `app.db`, all inside one transaction. */
interface AppWriter : SettingsWriter {
    /** Adds a workspace and returns its id. */
    fun insertWorkspace(name: String, nameKey: String, folder: String, createdAt: String): Int

    fun renameWorkspace(id: Int, name: String, nameKey: String)

    /** Marks a workspace as archived at [at], or as in use again when `null`. */
    fun archiveWorkspace(id: Int, at: String?)

    fun deleteWorkspace(id: Int)
}

/** `app.db` open for writing, with the pragmas of the data format. */
interface AppWritableStore : AppStore {
    /** Runs [block] in one transaction taken up front; anything it throws rolls the whole transaction back. */
    suspend fun <T> write(block: AppWriter.() -> T): T
}

/** What starting a data folder from nothing needs from its files. */
interface DataFolderFiles {
    /** Whether the folder does not exist or has nothing in it. */
    suspend fun folderIsEmpty(dataDir: String): Boolean = false

    /** Creates the folder and in it an `app.db` with every migration, applied at [createdAt]. */
    suspend fun createAppDatabase(dataDir: String, createdAt: String): Unit = error("not available here")
}

/** What creating and deleting workspaces needs from the files of a data folder. */
interface RegistryFiles {
    /** Opens `<dataDir>/app.db` for writing. */
    suspend fun openWritableApp(dataDir: String): AppWritableStore

    /**
     * Creates `<dataDir>/workspaces/<folder>/files` and a `workspace.db` with every migration
     * applied (recorded at [createdAt]).
     */
    suspend fun createWorkspaceFolder(dataDir: String, folder: String, createdAt: String)

    /** Makes the empty folder `<dataDir>/workspaces/<folder>/files` that an import fills; no database yet. */
    suspend fun prepareWorkspaceFolder(dataDir: String, folder: String) = Unit

    /** Removes `<dataDir>/workspaces/<folder>` with everything in it; `false` when it could not be removed. */
    suspend fun deleteWorkspaceFolder(dataDir: String, folder: String): Boolean

    /**
     * Removes the folder of a material's original file (the folder that holds [storedPath], a path inside the workspace
     * folder) after the material was deleted. A path that is not inside a folder of its own is left alone.
     */
    suspend fun deleteMaterialFolder(dataDir: String, folder: String, storedPath: String) = Unit

    /**
     * The absolute path of the original file of a material ([storedPath] is relative to the workspace folder), or
     * `null` when it is not there or leads outside the `files` folder of the workspace.
     */
    suspend fun originalFile(dataDir: String, folder: String, storedPath: String): String? = null

    /** Where the provider key is kept, or `null` for stores that keep no files. */
    fun keyStore(dataDir: String): com.luk3rr.mind.core.settings.KeyStore? = null

    /** The zip of the workspace folders, or `null` for stores that keep no files. */
    fun workspaceArchives(dataDir: String): com.luk3rr.mind.core.backup.WorkspaceArchives? = null

    /**
     * Applies the migrations a database of an older version lacks, in place: the `workspace.db` of [folder], or
     * `app.db` when it is `null`.
     */
    suspend fun migrate(dataDir: String, folder: String?, appliedAt: String) = Unit

    /** Writes the original file of a material at [storedPath] (a path inside the workspace folder). */
    suspend fun writeMaterialFile(dataDir: String, folder: String, storedPath: String, bytes: ByteArray) = Unit

    /** The pictures folder of a workspace, or `null` for stores that keep no files. */
    fun imageFiles(dataDir: String, folder: String): ImageFiles? = null
}

/** A workspace database that may be written; reading goes through the same locked connection. */
interface WritableWorkspaceStore : WorkspaceStore {
    /**
     * Runs [block] in one transaction taken up front (`BEGIN IMMEDIATE`). Anything it throws rolls the whole
     * transaction back, so a failure never leaves a half-written change.
     */
    suspend fun <T> write(block: WorkspaceWriter.() -> T): T
}

/** Opens the stores of a data folder; the platform modules implement it. */
interface StoreFactory :
    RegistryFiles,
    DataFolderFiles,
    PlanningFiles,
    CollectionsFiles,
    AcervoFiles {
    /** Where the covers of the materials of a workspace are kept, or `null` for stores that keep no files. */
    fun coverFiles(dataDir: String, folder: String): com.luk3rr.mind.core.library.CoverFiles? = null

    /** Opens `<dataDir>/app.db` read-only; fails with an exception when the file is missing. */
    suspend fun openApp(dataDir: String): AppStore

    /** Opens `<dataDir>/workspaces/<folder>/workspace.db` read-only. */
    suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore

    /** Opens `<dataDir>/workspaces/<folder>/workspace.db` for writing, with the pragmas of the data format. */
    suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore

    /** What the stores opened for writing commit, for live synchronization; nothing by default. */
    val writes: Flow<WriteSignal> get() = emptyFlow()

    /** The text of `<dataDir>/.mind-kmp-data`, or `null` when the folder has not been claimed. */
    suspend fun folderMarkerText(dataDir: String): String?

    /** Writes `<dataDir>/.mind-kmp-data`, creating the folder when it does not exist. */
    suspend fun writeFolderMarker(dataDir: String, text: String)

    /** Whether the file of that workspace exists. */
    suspend fun workspaceExists(dataDir: String, folder: String): Boolean

    /** The text of `<dataDir>/.mind-writer.lock`, or `null` when there is none. */
    suspend fun writerLockText(dataDir: String): String?

    /** Whether a process with that id is running; platforms that cannot tell answer `false`. */
    fun processAlive(pid: Int): Boolean
}

/** The migration ids the app understands, from the SQL files in `data/migrations`. */
data class KnownMigrations(
    val app: List<String>,
    val workspace: List<String>,
    val planning: List<String> = emptyList(),
    val collections: List<String> = emptyList(),
    val acervo: List<String> = emptyList(),
)
