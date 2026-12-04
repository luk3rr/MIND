/*
 * Filename: Dependent.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

/**
 * A row that points at another one, directly or through others. [owned] rows are deleted along with it; [changed]
 * ones are deleted or have a link emptied by that delete.
 */
internal data class Dependent(val table: String, val uid: String, val owned: Boolean, val changed: Boolean)

/** What the schema does to the row holding a [ref] when the row it points at is deleted. */
internal fun SQLiteConnection.onDelete(table: SyncedTable, ref: Ref): String? =
    rows("PRAGMA foreign_key_list(${table.name})").firstOrNull { it["from"] == ref.column }?.get("on_delete") as String?

internal fun SQLiteConnection.cascades(table: SyncedTable, ref: Ref): Boolean = onDelete(table, ref) == "CASCADE"

private fun SQLiteConnection.pointingAt(table: String, uid: String, owned: Boolean): List<Dependent> =
    SYNCED.flatMap { child ->
        child.refs.filter { it.table == table && it.column != "origin_item_id" }.flatMap { ref ->
            val sql = "SELECT uid FROM ${child.name} WHERE ${ref.column} = (SELECT id FROM $table WHERE uid = ?)"
            val deletedToo = owned && cascades(child, ref)
            rows(sql, uid).map { Dependent(child.name, it.getValue("uid") as String, deletedToo, owned) }
        }
    }

/** Everything that uses a row, parents before children. A row owned through any path counts as owned. */
internal fun SQLiteConnection.dependents(table: String, uid: String): List<Dependent> {
    val found = LinkedHashMap<Pair<String, String>, Dependent>()
    val pending = ArrayDeque(pointingAt(table, uid, true))
    while (pending.isNotEmpty()) {
        val next = pending.removeFirst()
        val key = next.table to next.uid
        val known = found[key]
        val merged = next.copy(
            owned = next.owned || known?.owned == true,
            changed = next.changed || known?.changed == true,
        )
        if (merged != known) {
            found[key] = merged
            pending.addAll(pointingAt(merged.table, merged.uid, merged.owned))
        }
    }
    return found.values.sortedBy { dependent -> SYNCED.indexOfFirst { it.name == dependent.table } }
}
