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
 * Makes the database at [path], taken out of a backup, forget which log it was: it becomes a log of its own and
 * compares everything with each peer again. A database that never had that, or cannot be read, is left as it is.
 */
internal fun forgetSyncLog(path: String) {
    try {
        BundledSQLiteDriver().open(path, OPEN_READWRITE).use { connection ->
            val known = connection.prepare("SELECT 1 FROM sqlite_master WHERE name = 'sync_log'").use { it.step() }
            if (known) connection.prepare("DELETE FROM sync_log").use { it.step() }
        }
    } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
        // What is wrong with it is found when it is checked.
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

/** The path of a new copy of the database [name] in [SYNC_BACKUPS] of [dir], named after [stamp]; makes the folder. */
internal fun newSyncBackup(dir: String, stamp: String, name: String = "workspace"): String {
    val folder = "$dir/$SYNC_BACKUPS"
    createDirectories(folder)
    val copy = "$name-${stamp.replace(':', '-')}"
    return generateSequence(0) { it + 1 }
        .map { n -> if (n == 0) "$folder/$copy.db" else "$folder/$copy-$n.db" }
        .first { !fileExists(it) }
}

/** Deletes the oldest copies of [name] beyond [KEEP_BACKUPS]; one that cannot be deleted is left for the next time. */
internal fun pruneSyncBackups(dir: String, name: String = "workspace") {
    val folder = "$dir/$SYNC_BACKUPS"
    listFiles(folder)
        .filter { (file) -> file.startsWith("$name-") && file.endsWith(".db") }
        .sortedWith(compareBy({ it.third }, { it.first }))
        .dropLast(KEEP_BACKUPS)
        .forEach { (file) -> deleteFile("$folder/$file") }
}

internal fun keepCopyBeforeExchange(dir: String, stamp: String, name: String) {
    val target = newSyncBackup(dir, stamp, name)
    val draft = "$target.part"
    deleteFile(draft)
    vacuumInto("$dir/$name.db", draft)
    renameFile(draft, target)
    pruneSyncBackups(dir, name)
}

/** Keeps a copy of `workspace.db` of [workspaceDir] as it is; throws when it cannot be made. */
internal fun keepCopyBeforeExchange(workspaceDir: String, stamp: String) =
    keepCopyBeforeExchange(workspaceDir, stamp, "workspace")

/** Keeps a copy of `planning.db` of [dataDir] as it is; throws when it cannot be made. */
internal fun keepPlanningBeforeExchange(dataDir: String, stamp: String) =
    keepCopyBeforeExchange(dataDir, stamp, "planning")

/** Keeps a copy of `collections.db` of [dataDir] as it is; throws when it cannot be made. */
internal fun keepCollectionsBeforeExchange(dataDir: String, stamp: String) =
    keepCopyBeforeExchange(dataDir, stamp, "collections")
