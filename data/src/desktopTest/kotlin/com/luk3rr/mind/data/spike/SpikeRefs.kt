/*
 * Filename: SpikeRefs.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

internal fun SQLiteConnection.resolve(table: String, uid: String): String =
    value("SELECT uid FROM sync_alias WHERE tbl = ? AND old = ?", table, uid) as String? ?: uid

internal fun SQLiteConnection.localId(table: String, uid: String): Long? =
    value("SELECT id FROM $table WHERE uid = ?", resolve(table, uid)) as Long?

/** The local number a deleted row had; it comes back under the same one. */
internal fun SQLiteConnection.formerId(table: String, uid: String): Long? =
    value("SELECT id FROM sync_gone WHERE tbl = ? AND uid = ?", table, resolve(table, uid)) as Long?

/**
 * Sets a local number apart for a cited row that never was here: deleted over there before the two met, or not
 * arrived yet. If the row comes, it takes this number, and the answer points at it.
 */
internal fun SQLiteConnection.reserveId(table: String, uid: String): Long {
    run(
        "INSERT INTO sqlite_sequence SELECT ?1, 0 WHERE NOT EXISTS (SELECT 1 FROM sqlite_sequence WHERE name = ?1)",
        table,
    )
    run("UPDATE sqlite_sequence SET seq = seq + 1 WHERE name = ?", table)
    val id = value("SELECT seq FROM sqlite_sequence WHERE name = ?", table) as Long
    run("INSERT INTO sync_gone VALUES (?, ?, ?)", table, resolve(table, uid), id)
    return id
}

/** Whether every row that [values] cannot exist without is here. */
internal fun SQLiteConnection.hasParents(table: SyncedTable, values: Row): Boolean = table.refs.all { ref ->
    val uid = values[ref.column] as String?
    uid == null || !cascades(table, ref) || localId(ref.table, uid) != null
}

/** Whether the row was deleted here at or after [version], so that whoever wrote it did not use the row since. */
private fun SQLiteConnection.deletedSince(table: String, uid: String, version: Version): Boolean {
    val known = resolve(table, uid)
    val deleted = value("SELECT 1 FROM sync_row WHERE tbl = ? AND uid = ? AND deleted = 1", table, known) != null
    return deleted && versionOf(table, known) > version
}

/**
 * A row pointing at one that is not here waits for it: applying it now would drop the link for good. Only a row
 * written before the delete made here is applied with an empty link, or dropped when it cannot exist without it. A
 * later one used the row, which therefore comes back from over there.
 */
internal fun SQLiteConnection.parentsOf(change: Change, values: Row): Parents {
    val table = tableNamed(change.table)
    val missing = table.refs.filter { ref ->
        val uid = values[ref.column] as String?
        uid != null && localId(ref.table, uid) == null
    }
    return when {
        missing.any { !deletedSince(it.table, values[it.column] as String, change.version) } -> Parents.NOT_YET
        missing.any { cascades(table, it) } -> Parents.GONE
        else -> Parents.READY
    }
}
