/*
 * Filename: DatabaseCopy.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** The SQLite flag `SQLITE_OPEN_READONLY`. */
private const val OPEN_READONLY = 1

/** The SQLite flag `SQLITE_OPEN_READWRITE`. */
private const val OPEN_READWRITE = 2

/** Where the copies taken before a workspace changes format stay; the app never removes them. */
internal const val FORMAT_BACKUPS = "format-backups"

/** Where the copies taken before something replaces data of a workspace by synchronization stay. */
internal const val SYNC_BACKUPS = "sync-backups"

/** How many of those copies a workspace keeps: the newest ones. */
internal const val KEEP_BACKUPS = 5

/** Copies a database to a new file with `VACUUM INTO`: consistent, whatever the app is doing. */
internal fun vacuumInto(source: String, target: String) {
    BundledSQLiteDriver().open(source, OPEN_READONLY).use { connection ->
        waitForLocks(connection)
        connection.prepare("VACUUM INTO ?").use { statement ->
            statement.bindText(1, target)
            statement.step()
        }
    }
}

/** Whether a database passes the integrity check; `false` too when it cannot even be opened as one. */
internal fun isSoundDatabase(path: String): Boolean = try {
    BundledSQLiteDriver().open(path, OPEN_READONLY).use { connection ->
        connection.prepare("PRAGMA quick_check").use { it.step() && it.getText(0) == "ok" }
    }
} catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
    false
}

/** Brings everything a database holds into its one file, with no log beside it; throws while another holds it. */
internal fun makeSingleFile(path: String) {
    BundledSQLiteDriver().open(path, OPEN_READWRITE).use { connection ->
        val mode = connection.prepare("PRAGMA journal_mode = DELETE").use { if (it.step()) it.getText(0) else "" }
        check(mode == "delete") { "the database is in use" }
    }
}

/**
 * Keeps a copy of `workspace.db` of [workspaceDir] as it is, when it is about to receive migrations. A new database
 * has nothing to keep. The copy gets its name only once it is whole; when it cannot be made this throws, so nothing
 * is converted without it.
 */
internal fun keepCopyBeforeMigrating(workspaceDir: String, migrations: List<Migration>, stamp: String) {
    val database = "$workspaceDir/workspace.db"
    val applied = readOnlyDriver(database).use { it.appliedMigrationIds() }.toSet()
    val first = migrations.firstOrNull { it.id !in applied }?.id
    if (applied.isEmpty() || first == null) return
    val folder = "$workspaceDir/$FORMAT_BACKUPS"
    createDirectories(folder)
    val target = "$folder/workspace-${stamp.replace(':', '-')}-before-${first.removeSuffix(".sql")}.db"
    val draft = "$target.part"
    deleteFile(draft)
    vacuumInto(database, draft)
    renameFile(draft, target)
}

/** The path of a new copy in [SYNC_BACKUPS] of [workspaceDir], named after [stamp]; makes the folder. */
internal fun newSyncBackup(workspaceDir: String, stamp: String): String {
    val folder = "$workspaceDir/$SYNC_BACKUPS"
    createDirectories(folder)
    val name = "workspace-${stamp.replace(':', '-')}"
    return generateSequence(0) { it + 1 }
        .map { n -> if (n == 0) "$folder/$name.db" else "$folder/$name-$n.db" }
        .first { !fileExists(it) }
}

/** Deletes the oldest copies beyond [KEEP_BACKUPS]; one that cannot be deleted is left for the next time. */
internal fun pruneSyncBackups(workspaceDir: String) {
    val folder = "$workspaceDir/$SYNC_BACKUPS"
    listFiles(folder)
        .filter { (name) -> name.startsWith("workspace-") && name.endsWith(".db") }
        .sortedWith(compareBy({ it.third }, { it.first }))
        .dropLast(KEEP_BACKUPS)
        .forEach { (name) -> deleteFile("$folder/$name") }
}

/** Keeps a copy of `workspace.db` of [workspaceDir] as it is; throws when it cannot be made. */
internal fun keepCopyBeforeExchange(workspaceDir: String, stamp: String) {
    val target = newSyncBackup(workspaceDir, stamp)
    val draft = "$target.part"
    deleteFile(draft)
    vacuumInto("$workspaceDir/workspace.db", draft)
    renameFile(draft, target)
    pruneSyncBackups(workspaceDir)
}
