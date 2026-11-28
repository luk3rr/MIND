/*
 * Filename: BundledStoreFactory.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WRITER_LOCK_FILE
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore

/** The text of a file, or `null` when it does not exist; the platform modules implement it. */
internal expect fun readTextOrNull(path: String): String?

/** Whether a process is running (`false` where the platform cannot tell). */
internal expect fun isProcessAlive(pid: Int): Boolean

/** Minutes the device's time zone is behind UTC at an instant, like `Date.getTimezoneOffset`; one per platform. */
internal expect fun systemTzOffset(epochMs: Long): Int

/** Writes a small text file in one step (a temporary file, then a rename); the platform modules implement it. */
internal expect fun writeTextAtomically(path: String, text: String)

/** The SQLite flag `SQLITE_OPEN_READONLY`: the file is never written, not even by accident. */
private const val SQLITE_OPEN_READONLY = 1

/** The SQLite flag `SQLITE_OPEN_READWRITE`: the file must already exist; it is never created. */
private const val SQLITE_OPEN_READWRITE = 2

/** How long a statement waits for another connection's lock, in milliseconds. */
private const val BUSY_TIMEOUT_MS = 5_000

/** Whether a file exists; the platform modules implement it with their file API. */
internal expect fun fileExists(path: String): Boolean

private fun readOnlyDriver(path: String): BundledSqlDriver {
    require(fileExists(path)) { "missing database: $path" }
    return BundledSqlDriver(BundledSQLiteDriver().open(path, SQLITE_OPEN_READONLY))
}

/**
 * A connection that may write, set up like the one of the Electron app (`foreign_keys` on, WAL journal) so the
 * file it leaves behind opens there without a difference. A write transaction takes the lock up front.
 */
private fun writableDriver(path: String): BundledSqlDriver {
    require(fileExists(path)) { "missing database: $path" }
    val connection = BundledSQLiteDriver().open(path, SQLITE_OPEN_READWRITE)
    try {
        connection.execSQL("PRAGMA busy_timeout = $BUSY_TIMEOUT_MS")
        connection.execSQL("PRAGMA foreign_keys = ON")
        connection.execSQL("PRAGMA journal_mode = WAL")
    } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
        connection.close()
        throw error
    }
    return BundledSqlDriver(connection, beginSql = "BEGIN IMMEDIATE")
}

/** Opens the databases of a data folder with the bundled SQLite; they are read-only unless asked otherwise. */
class BundledStoreFactory : StoreFactory {
    override suspend fun openApp(dataDir: String): AppStore = SqlAppStore(readOnlyDriver("$dataDir/app.db"))

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore =
        SqlWorkspaceStore(readOnlyDriver("$dataDir/workspaces/$folder/workspace.db"))

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore =
        SqlWritableWorkspaceStore(writableDriver("$dataDir/workspaces/$folder/workspace.db"))

    override suspend fun folderMarkerText(dataDir: String): String? = readTextOrNull("$dataDir/$FOLDER_MARKER_FILE")

    override suspend fun writeFolderMarker(dataDir: String, text: String) =
        writeTextAtomically("$dataDir/$FOLDER_MARKER_FILE", text)

    override suspend fun workspaceExists(dataDir: String, folder: String): Boolean =
        fileExists("$dataDir/workspaces/$folder/workspace.db")

    override suspend fun writerLockText(dataDir: String): String? = readTextOrNull("$dataDir/$WRITER_LOCK_FILE")

    override fun processAlive(pid: Int): Boolean = isProcessAlive(pid)
}
