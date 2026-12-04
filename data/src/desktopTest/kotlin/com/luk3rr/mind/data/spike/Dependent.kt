/*
 * Filename: Dependent.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

/** A row that points at another one, directly or through others. [owned] rows are deleted along with it. */
internal data class Dependent(val table: String, val uid: String, val owned: Boolean)

/** Whether deleting the row a [ref] points at deletes the row holding it, as the schema declares it. */
internal fun SQLiteConnection.cascades(table: SyncedTable, ref: Ref): Boolean =
    rows("PRAGMA foreign_key_list(${table.name})").any { it["from"] == ref.column && it["on_delete"] == "CASCADE" }

private fun SQLiteConnection.pointingAt(table: String, uid: String, owned: Boolean): List<Dependent> =
    SYNCED.flatMap { child ->
        child.refs.filter { it.table == table && it.column != "origin_item_id" }.flatMap { ref ->
            val sql = "SELECT uid FROM ${child.name} WHERE ${ref.column} = (SELECT id FROM $table WHERE uid = ?)"
            val deletedToo = owned && cascades(child, ref)
            rows(sql, uid).map { Dependent(child.name, it.getValue("uid") as String, deletedToo) }
        }
    }

/** Everything that uses a row, parents before children. A row owned through any path counts as owned. */
internal fun SQLiteConnection.dependents(table: String, uid: String): List<Dependent> {
    val found = LinkedHashMap<Pair<String, String>, Dependent>()
    val pending = ArrayDeque(pointingAt(table, uid, true))
    while (pending.isNotEmpty()) {
        val next = pending.removeFirst()
        val known = found[next.table to next.uid]
        if (known == null || (next.owned && !known.owned)) {
            found[next.table to next.uid] = next
            pending.addAll(pointingAt(next.table, next.uid, next.owned))
        }
    }
    return found.values.sortedBy { dependent -> SYNCED.indexOfFirst { it.name == dependent.table } }
}

/** Removes a row that lost to a delete, keeping what this device had written and the other had not seen. */
private fun SQLiteConnection.remove(change: Change, uid: String, used: List<Dependent>, batch: Batch) {
    val table = tableNamed(change.table)
    wireRow(table, uid)?.let { keepIfLost(table.name, uid, it, change.base) }
    val owned = used.filter { it.owned }
    owned.forEach {
        val row = checkNotNull(wireRow(tableNamed(it.table), it.uid))
        keepIfLost(it.table, it.uid, row, batch.deletion(it.table, it.uid)?.base)
    }
    run("DELETE FROM ${table.name} WHERE uid = ?", uid)
    owned.forEach { accept(it.table, it.uid, change.version, deleted = true) }
}

/**
 * Applies a delete that is newer than the row. The latest action wins (FR-5): when something used the row after it
 * was deleted over there, the row stays here and goes back, with everything that uses it, so the links return.
 */
internal fun SQLiteConnection.applyDelete(change: Change, uid: String, batch: Batch): Boolean {
    val table = tableNamed(change.table)
    val exists = wireRow(table, uid) != null
    val used = if (exists) dependents(table.name, uid) else emptyList()
    if (used.any { versionOf(it.table, it.uid) > change.version }) {
        touch(table.name, uid, change.version)
        used.forEach {
            touch(it.table, it.uid, batch.change(it.table, it.uid)?.version ?: versionOf(it.table, it.uid))
        }
        return true
    }
    if (exists) remove(change, uid, used, batch)
    accept(table.name, uid, change.version, deleted = true)
    return exists
}
