/*
 * Filename: BundledStoreFactory.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WRITER_LOCK_FILE
import com.luk3rr.mind.core.store.WorkspaceStore

/** The text of a file, or `null` when it does not exist; the platform modules implement it. */
internal expect fun readTextOrNull(path: String): String?

/** Whether a process is running (`false` where the platform cannot tell). */
internal expect fun isProcessAlive(pid: Int): Boolean

/** The SQLite flag `SQLITE_OPEN_READONLY`: the file is never written, not even by accident. */
private const val SQLITE_OPEN_READONLY = 1

/** Whether a file exists; the platform modules implement it with their file API. */
internal expect fun fileExists(path: String): Boolean

private fun readOnlyDriver(path: String): BundledSqlDriver {
    require(fileExists(path)) { "missing database: $path" }
    return BundledSqlDriver(BundledSQLiteDriver().open(path, SQLITE_OPEN_READONLY))
}

/** Opens the databases of a data folder with the bundled SQLite, always read-only. */
class BundledStoreFactory : StoreFactory {
    override suspend fun openApp(dataDir: String): AppStore = SqlAppStore(readOnlyDriver("$dataDir/app.db"))

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore =
        SqlWorkspaceStore(readOnlyDriver("$dataDir/workspaces/$folder/workspace.db"))

    override suspend fun workspaceExists(dataDir: String, folder: String): Boolean =
        fileExists("$dataDir/workspaces/$folder/workspace.db")

    override suspend fun writerLockText(dataDir: String): String? = readTextOrNull("$dataDir/$WRITER_LOCK_FILE")

    override fun processAlive(pid: Int): Boolean = isProcessAlive(pid)
}
