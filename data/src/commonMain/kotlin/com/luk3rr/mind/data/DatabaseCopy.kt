/*
 * Filename: DatabaseCopy.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** The SQLite flag `SQLITE_OPEN_READONLY`. */
private const val OPEN_READONLY = 1

/** Where the copies taken before a workspace changes format stay; the app never removes them. */
internal const val FORMAT_BACKUPS = "format-backups"

/** Copies a database to a new file with `VACUUM INTO`: consistent, whatever the app is doing. */
internal fun vacuumInto(source: String, target: String) {
    BundledSQLiteDriver().open(source, OPEN_READONLY).use { connection ->
        connection.prepare("VACUUM INTO ?").use { statement ->
            statement.bindText(1, target)
            statement.step()
        }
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
