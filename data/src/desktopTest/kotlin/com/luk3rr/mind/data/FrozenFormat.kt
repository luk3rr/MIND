/*
 * Filename: FrozenFormat.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File

/** The first workspace migration written after the databases of `fixtures/parity` were frozen. */
private const val FIRST_AFTER_FREEZE = "0009"

/** The format of the frozen databases, and of every workspace before the continuous synchronization. */
internal val frozenMigrations = GeneratedMigrations.workspace.filter { it.id < FIRST_AFTER_FREEZE }

/** The column a frozen database does not have and the recordings therefore never list. */
internal val columnsAfterFreeze =
    setOf(
        "uid", "deleted_at", "review_approval", "review_discarded", "device", "merged_into", "folder_id",
        "file_sha256", "file_size",
    )

/** Runs [migrations] over the database file, creating it when it is missing. */
internal fun migrateFile(database: File, migrations: List<Migration> = GeneratedMigrations.workspace) {
    BundledSQLiteDriver().open(database.absolutePath).use { connection ->
        MigrationRunner(BundledSqlDriver(connection)) { "2026-03-10T15:00:00.000Z" }.apply(migrations)
    }
}

/** Brings every workspace of a copied data folder to the current format. */
internal fun migrateWorkspaces(dataDir: File) {
    File(dataDir, "workspaces").listFiles().orEmpty()
        .map { File(it, "workspace.db") }
        .filter { it.isFile }
        .forEach { migrateFile(it) }
}

/** The names of the tables, indexes, triggers and views that exist only after the freeze. */
internal fun objectsAfterFreeze(): Set<String> {
    fun names(migrations: List<Migration>): Set<String> = BundledSQLiteDriver().open(":memory:").use { connection ->
        MigrationRunner(BundledSqlDriver(connection)) { "2026-03-10T15:00:00.000Z" }.apply(migrations)
        connection.prepare("SELECT name FROM sqlite_master").use { statement ->
            buildSet { while (statement.step()) add(statement.getText(0)) }
        }
    }
    return names(GeneratedMigrations.workspace) - names(frozenMigrations)
}
