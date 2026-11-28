/*
 * Filename: MigrationRunner.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver

private const val BREAKPOINT = "--> statement-breakpoint"
private const val ENSURE_TABLE =
    "CREATE TABLE IF NOT EXISTS _migrations (id TEXT PRIMARY KEY, applied_at TEXT NOT NULL)"

/** The ids recorded in `_migrations`, or an empty list when the table does not exist yet. */
fun SqlDriver.appliedMigrationIds(): List<String> = try {
    executeQuery(
        null,
        "SELECT id FROM _migrations ORDER BY id",
        { cursor ->
            val ids = mutableListOf<String>()
            while (cursor.next().value) ids += checkNotNull(cursor.getString(0))
            QueryResult.Value(ids)
        },
        0,
    ).value
} catch (
    @Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception,
) {
    emptyList()
}

/**
 * Applies pending migrations in order, each in its own transaction, and records them in
 * `_migrations` like the TypeScript core does. A database that holds an id this version does not
 * know is refused instead of changed.
 */
class MigrationRunner(private val driver: SqlDriver, private val appliedAt: () -> String) {
    private val transacter = object : TransacterImpl(driver) {}

    fun apply(migrations: List<Migration>) {
        driver.execute(null, ENSURE_TABLE, 0)
        val applied = driver.appliedMigrationIds().toSet()
        val known = migrations.map { it.id }.toSet()
        val unknown = applied - known
        require(unknown.isEmpty()) { "database from a newer version: $unknown" }
        for (migration in migrations) {
            if (migration.id in applied) continue
            transacter.transaction {
                migration.sql
                    .split(BREAKPOINT)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { driver.execute(null, it, 0) }
                driver.execute(null, "INSERT INTO _migrations (id, applied_at) VALUES (?, ?)", 2) {
                    bindString(0, migration.id)
                    bindString(1, appliedAt())
                }
            }
        }
    }
}
