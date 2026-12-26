/*
 * Filename: BundledStoreFactory.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small function per thing the store factory opens or reads

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.store.AcervoStore
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.CollectionsStore
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.ImageFiles
import com.luk3rr.mind.core.store.PlanningStore
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WRITER_LOCK_FILE
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.sync.WriteSignal
import com.luk3rr.mind.core.sync.originalRemoval
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.random.Random
import kotlin.time.Clock

/** The text of a file, or `null` when it does not exist; the platform modules implement it. */
internal expect fun readTextOrNull(path: String): String?

internal expect fun readBytesOrNull(path: String): ByteArray?

/** The zip and `.xlsx` formats of the import, which the platform provides. */
internal expect fun keyStoreOf(
    dataDir: String,
    environment: Map<String, String>?,
): com.luk3rr.mind.core.settings.KeyStore

internal expect fun httpFetch(): com.luk3rr.mind.core.settings.HttpFetch

/** The browser of the system, when this platform opens pages from the core. */
internal expect fun linkOpener(): com.luk3rr.mind.core.LinkOpener?

internal expect fun importFormats(): com.luk3rr.mind.core.importing.ImportFormats

/** The web, as this platform reaches it. */
internal expect fun webPages(): com.luk3rr.mind.core.ingestion.WebPages

/** What this platform reads beyond plain text; it may keep files of its own under [dataDir]. */
internal expect fun documentReader(dataDir: String): com.luk3rr.mind.core.ingestion.MaterialExtractor

/** The real path of [storedPath] under [root] when it is a file inside `root/files`, else `null`. */
internal expect fun containedFile(root: String, storedPath: String): String?

/** Opens files in the application of the system; `null` where the platform does not. */
internal expect fun systemOpener(): com.luk3rr.mind.core.library.FileOpener?

/** Reads and draws PDF files, keeping what it makes for them under [dataDir]; `null` where the platform does not. */
internal expect fun pdfDocuments(dataDir: String): com.luk3rr.mind.core.reader.PdfDocuments?

/** Reads the folder of the book catalog and keeps its covers; `null` where the platform has no catalog of books. */
internal expect fun bookFiles(dataDir: String): com.luk3rr.mind.core.acervo.BookFiles?

/** The kept covers of the materials of a workspace, in the folder at [path]. */
internal expect fun coverFilesOf(path: String): com.luk3rr.mind.core.library.CoverFiles

/** The folder of the covers of a workspace: outside the workspace folder, so no backup carries it. */
private fun materialCovers(dataDir: String, folder: String) = "$dataDir/cache/materials/$folder"

/** The backups of the workspaces of a data folder, which the platform provides. */
internal expect fun workspaceArchivesOf(dataDir: String): com.luk3rr.mind.core.backup.WorkspaceArchives

/** The backups of the planning of a data folder, which the platform provides. */
internal expect fun planningCopiesOf(dataDir: String): com.luk3rr.mind.core.planning.PlanningCopies

/** The backups of the collections of a data folder, which the platform provides. */
internal expect fun collectionsCopiesOf(dataDir: String): com.luk3rr.mind.core.collections.CollectionsCopies

internal expect fun writeBytesAtomically(path: String, bytes: ByteArray)

internal expect fun deleteFile(path: String)

/** Gives a file its final name in one step. */
internal expect fun renameFile(from: String, to: String)

/** The files of a folder as name, size and last change in milliseconds; empty when the folder is not there. */
internal expect fun listFiles(path: String): List<Triple<String, Long, Long>>

internal expect fun sha256Hex(bytes: ByteArray): String

/** Whether a process is running (`false` where the platform cannot tell). */
internal expect fun isProcessAlive(pid: Int): Boolean

/** Minutes the device's time zone is behind UTC at an instant, like `Date.getTimezoneOffset`; one per platform. */
internal expect fun systemTzOffset(epochMs: Long): Int

/** Writes a small text file in one step (a temporary file, then a rename); the platform modules implement it. */
internal expect fun writeTextAtomically(path: String, text: String)

/** Whether the folder is not there or has nothing in it. */
internal expect fun isEmptyFolder(path: String): Boolean

/** Creates a folder and the ones above it; the platform modules implement it. */
internal expect fun createDirectories(path: String)

/** Removes a folder with everything in it; `false` when something stayed. */
internal expect fun deleteRecursively(path: String): Boolean

/** The text in its NFKC form (`String.normalize("NFKC")` of JavaScript); the platform modules implement it. */
internal expect fun nfkc(text: String): String

/** The text in its NFD form; the platform modules implement it. */
internal expect fun nfd(text: String): String

/** The SQLite flag `SQLITE_OPEN_READONLY`: the file is never written, not even by accident. */
private const val SQLITE_OPEN_READONLY = 1

/** The SQLite flag `SQLITE_OPEN_READWRITE`: the file must already exist; it is never created. */
private const val SQLITE_OPEN_READWRITE = 2

/** The SQLite flag `SQLITE_OPEN_CREATE`: with it a file that does not exist is created. */
private const val SQLITE_OPEN_CREATE = 4

/** How long a statement waits for another connection's lock, in milliseconds. */
private const val BUSY_TIMEOUT_MS = 5_000

/** The file of a data folder that holds the identifier its changes are written by. */
internal const val WRITER_ID_FILE = "writer-id"

private const val WRITER_ID_BYTES = 16

/** How many writes wait to be read before the oldest are dropped; they only say "something changed". */
private const val WRITE_BUFFER = 64

/** Whether a file exists; the platform modules implement it with their file API. */
internal expect fun fileExists(path: String): Boolean

/** Makes the connection wait for the lock of another one, such as the last one closing, instead of failing. */
internal fun waitForLocks(connection: SQLiteConnection) = connection.execSQL("PRAGMA busy_timeout = $BUSY_TIMEOUT_MS")

internal fun readOnlyDriver(path: String): BundledSqlDriver {
    require(fileExists(path)) { "missing database: $path" }
    return BundledSqlDriver(BundledSQLiteDriver().open(path, SQLITE_OPEN_READONLY).also(::waitForLocks))
}

/**
 * A connection that may write, set up for the data format (`foreign_keys` on, WAL journal), the same earlier
 * versions of the app used. A write transaction takes the lock up front.
 */
internal fun writableDriver(path: String): BundledSqlDriver {
    require(fileExists(path)) { "missing database: $path" }
    val connection = BundledSQLiteDriver().open(path, SQLITE_OPEN_READWRITE)
    try {
        waitForLocks(connection)
        connection.execSQL("PRAGMA foreign_keys = ON")
        connection.execSQL("PRAGMA journal_mode = WAL")
    } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
        connection.close()
        throw error
    }
    return BundledSqlDriver(connection, beginSql = "BEGIN IMMEDIATE")
}

/** A new database in WAL mode with every migration applied, then closed. */
private fun createDatabase(path: String, migrations: List<Migration>, appliedAt: String) {
    BundledSQLiteDriver().open(path, SQLITE_OPEN_READWRITE or SQLITE_OPEN_CREATE).use { connection ->
        connection.execSQL("PRAGMA foreign_keys = ON")
        connection.execSQL("PRAGMA journal_mode = WAL")
        MigrationRunner(BundledSqlDriver(connection)) { appliedAt }.apply(migrations)
    }
}

/** Brings a database of an older version to the current schema, in place. */
internal fun migrateDatabase(path: String, migrations: List<Migration>, appliedAt: String) {
    BundledSQLiteDriver().open(path, SQLITE_OPEN_READWRITE).use { connection ->
        connection.execSQL("PRAGMA foreign_keys = ON")
        connection.execSQL("PRAGMA journal_mode = WAL")
        MigrationRunner(BundledSqlDriver(connection)) { appliedAt }.apply(migrations)
    }
}

/** Who the changes of this data folder are written by: a random identifier, made on the first need. */
internal fun writerId(dataDir: String): String {
    val path = "$dataDir/$WRITER_ID_FILE"
    return readTextOrNull(path)?.trim()?.takeIf { it.isNotEmpty() }
        ?: Random.nextBytes(WRITER_ID_BYTES).toHexString().also { writeTextAtomically(path, it) }
}

/** Opens the databases of a data folder with the bundled SQLite; they are read-only unless asked otherwise. */
@Suppress("TooManyFunctions") // the port has one function per file operation of a data folder
class BundledStoreFactory(
    /** The environment variables; `null` reads the real ones. Tests give their own. */
    private val environment: Map<String, String>? = null,
    /** The clock the changes of a workspace are stamped with, in epoch milliseconds. */
    private val nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : StoreFactory {
    private val written = MutableSharedFlow<WriteSignal>(
        extraBufferCapacity = WRITE_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    override val writes: Flow<WriteSignal> = written.asSharedFlow()

    override suspend fun openApp(dataDir: String): AppStore = SqlAppStore(readOnlyDriver("$dataDir/app.db"))

    override suspend fun openWritableApp(dataDir: String): AppWritableStore =
        SqlWritableAppStore(writableDriver("$dataDir/app.db"))

    override suspend fun folderIsEmpty(dataDir: String) = isEmptyFolder(dataDir)

    override suspend fun createAppDatabase(dataDir: String, createdAt: String) {
        createDirectories(dataDir)
        createDatabase("$dataDir/app.db", GeneratedMigrations.app, createdAt)
    }

    override suspend fun createWorkspaceFolder(dataDir: String, folder: String, createdAt: String) {
        createDirectories("$dataDir/workspaces/$folder/files")
        try {
            createDatabase("$dataDir/workspaces/$folder/workspace.db", GeneratedMigrations.workspace, createdAt)
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            deleteRecursively("$dataDir/workspaces/$folder")
            throw error
        }
    }

    override suspend fun deleteWorkspaceFolder(dataDir: String, folder: String): Boolean {
        deleteRecursively(materialCovers(dataDir, folder))
        return deleteRecursively("$dataDir/workspaces/$folder")
    }

    override fun coverFiles(dataDir: String, folder: String) = coverFilesOf(materialCovers(dataDir, folder))

    override suspend fun deleteMaterialFolder(dataDir: String, folder: String, storedPath: String) {
        // Only the folder of its own inside `files/` (or the file alone, for the older paths right in `files/`); never
        // `files/` itself, the pictures or anything above them.
        originalRemoval(storedPath)?.let { deleteRecursively("$dataDir/workspaces/$folder/$it") }
    }

    override suspend fun originalFile(dataDir: String, folder: String, storedPath: String) =
        containedFile("$dataDir/workspaces/$folder", storedPath)

    override suspend fun writeMaterialFile(dataDir: String, folder: String, storedPath: String, bytes: ByteArray) {
        require(".." !in storedPath.split('/')) { "the path leaves the workspace folder" }
        createDirectories("$dataDir/workspaces/$folder/" + storedPath.substringBeforeLast('/'))
        writeBytesAtomically("$dataDir/workspaces/$folder/$storedPath", bytes)
    }

    override suspend fun prepareWorkspaceFolder(dataDir: String, folder: String) {
        createDirectories("$dataDir/workspaces/$folder/files")
    }

    override suspend fun migrate(dataDir: String, folder: String?, appliedAt: String) = if (folder == null) {
        migrateDatabase("$dataDir/app.db", GeneratedMigrations.app, appliedAt)
    } else {
        val workspaceDir = "$dataDir/workspaces/$folder"
        keepCopyBeforeMigrating(workspaceDir, GeneratedMigrations.workspace, appliedAt)
        migrateDatabase("$workspaceDir/workspace.db", GeneratedMigrations.workspace, appliedAt)
    }

    override suspend fun planningExists(dataDir: String) = fileExists(planningFile(dataDir))

    override suspend fun createPlanning(dataDir: String, appliedAt: String) {
        // Made aside and renamed, so a failure in between never leaves a database with only part of its tables.
        val draft = planningFile(dataDir) + ".new"
        listOf("", "-wal", "-shm").forEach { deleteFile(draft + it) }
        createDatabase(draft, GeneratedMigrations.planning, appliedAt)
        renameFile(draft, planningFile(dataDir))
    }

    override suspend fun openPlanning(dataDir: String, writable: Boolean): PlanningStore {
        val path = planningFile(dataDir)
        if (!writable) return SqlPlanningStore(readOnlyDriver(path))
        return SqlPlanningStore(
            writableDriver(path),
            writer = ChangeWriter(writerId(dataDir), nowMs),
            keepCopy = { keepPlanningBeforeExchange(dataDir, it) },
            onWritten = { written.tryEmit(WriteSignal.Planning) },
        )
    }

    override fun planningCopies(dataDir: String) = planningCopiesOf(dataDir)

    override suspend fun migratePlanning(dataDir: String, appliedAt: String) =
        migrateDatabase(planningFile(dataDir), GeneratedMigrations.planning, appliedAt)

    private fun planningFile(dataDir: String) = "$dataDir/planning.db"

    override suspend fun collectionsExists(dataDir: String) = fileExists(collectionsFile(dataDir))

    override suspend fun createCollections(dataDir: String, appliedAt: String) {
        // Made aside and renamed, so a failure in between never leaves a database with only part of its tables.
        val draft = collectionsFile(dataDir) + ".new"
        listOf("", "-wal", "-shm").forEach { deleteFile(draft + it) }
        createDatabase(draft, GeneratedMigrations.collections, appliedAt)
        renameFile(draft, collectionsFile(dataDir))
    }

    override suspend fun openCollections(dataDir: String, writable: Boolean): CollectionsStore {
        val path = collectionsFile(dataDir)
        if (!writable) return SqlCollectionsStore(readOnlyDriver(path))
        return SqlCollectionsStore(
            writableDriver(path),
            writer = ChangeWriter(writerId(dataDir), nowMs),
            keepCopy = { keepCollectionsBeforeExchange(dataDir, it) },
            onWritten = { written.tryEmit(WriteSignal.Collections) },
        )
    }

    override suspend fun migrateCollections(dataDir: String, appliedAt: String) =
        migrateDatabase(collectionsFile(dataDir), GeneratedMigrations.collections, appliedAt)

    override fun collectionsCopies(dataDir: String) = collectionsCopiesOf(dataDir)

    private fun collectionsFile(dataDir: String) = "$dataDir/collections.db"

    override suspend fun acervoExists(dataDir: String) = fileExists(acervoFile(dataDir))

    override suspend fun createAcervo(dataDir: String, appliedAt: String) {
        // Made aside and renamed, so a failure in between never leaves a database with only part of its tables.
        val draft = acervoFile(dataDir) + ".new"
        listOf("", "-wal", "-shm").forEach { deleteFile(draft + it) }
        createDatabase(draft, GeneratedMigrations.acervo, appliedAt)
        renameFile(draft, acervoFile(dataDir))
    }

    override suspend fun openAcervo(dataDir: String, writable: Boolean): AcervoStore {
        val path = acervoFile(dataDir)
        if (!writable) return SqlAcervoStore(readOnlyDriver(path))
        return SqlAcervoStore(
            writableDriver(path),
            writer = ChangeWriter(writerId(dataDir), nowMs),
            keepCopy = { keepCopyBeforeExchange(dataDir, it, "acervo") },
            onWritten = { written.tryEmit(WriteSignal.Acervo) },
        )
    }

    override suspend fun migrateAcervo(dataDir: String, appliedAt: String) =
        migrateDatabase(acervoFile(dataDir), GeneratedMigrations.acervo, appliedAt)

    override suspend fun keepAcervoCopy(dataDir: String, why: String) = keepCopyBeforeExchange(dataDir, why, "acervo")

    private fun acervoFile(dataDir: String) = "$dataDir/acervo.db"

    override fun workspaceArchives(dataDir: String) = workspaceArchivesOf(dataDir)

    override fun keyStore(dataDir: String) = keyStoreOf(dataDir, environment)

    override fun imageFiles(dataDir: String, folder: String): ImageFiles =
        FolderImageFiles("$dataDir/workspaces/$folder/files/images")

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore =
        SqlWorkspaceStore(readOnlyDriver("$dataDir/workspaces/$folder/workspace.db"))

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore =
        SqlWritableWorkspaceStore(
            writableDriver("$dataDir/workspaces/$folder/workspace.db"),
            writer = ChangeWriter(writerId(dataDir), nowMs),
            keepCopy = { keepCopyBeforeExchange("$dataDir/workspaces/$folder", it) },
            onWritten = { written.tryEmit(WriteSignal.Workspace(folder)) },
        )

    override suspend fun folderMarkerText(dataDir: String): String? = readTextOrNull("$dataDir/$FOLDER_MARKER_FILE")

    override suspend fun writeFolderMarker(dataDir: String, text: String) =
        writeTextAtomically("$dataDir/$FOLDER_MARKER_FILE", text)

    override suspend fun workspaceExists(dataDir: String, folder: String): Boolean =
        fileExists("$dataDir/workspaces/$folder/workspace.db")

    override suspend fun writerLockText(dataDir: String): String? = readTextOrNull("$dataDir/$WRITER_LOCK_FILE")

    override fun processAlive(pid: Int): Boolean = isProcessAlive(pid)
}
