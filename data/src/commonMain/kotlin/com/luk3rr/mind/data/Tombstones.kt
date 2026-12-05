/*
 * Filename: Tombstones.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver

/** The moment of the write in progress, as the other times of the database are written. */
private const val WRITE_TIME = "strftime('%Y-%m-%dT%H:%M:%fZ', (SELECT now_ms FROM writer) / 1000.0, 'unixepoch')"

/** [WRITE_TIME], for a row that is built before it is written. */
internal fun SqlDriver.writeTime(): String = rows("SELECT $WRITE_TIME") { checkNotNull(Columns(it).text()) }.single()

/**
 * Deletes the rows of a synced [table] that [where] selects: they are marked, never removed. Rows already marked keep
 * the time they were deleted at.
 */
internal fun SqlDriver.markDeleted(table: String, where: String = "1", parameters: List<Any?> = emptyList()) =
    run("UPDATE $table SET deleted_at = $WRITE_TIME WHERE deleted_at IS NULL AND ($where)", parameters)
