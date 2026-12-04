/*
 * Filename: SpikeMerge.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import kotlinx.serialization.json.JsonPrimitive

private fun SQLiteConnection.resolve(table: String, uid: String): String =
    value("SELECT uid FROM sync_alias WHERE tbl = ? AND old = ?", table, uid) as String? ?: uid

private fun SQLiteConnection.localId(table: String, uid: String): Long? =
    value("SELECT id FROM $table WHERE uid = ?", resolve(table, uid)) as Long?

/** The local number a deleted row had; it comes back under the same one. */
private fun SQLiteConnection.formerId(table: String, uid: String): Long? =
    value("SELECT id FROM sync_gone WHERE tbl = ? AND uid = ?", table, resolve(table, uid)) as Long?

/** Whether every row that [values] cannot exist without is here. */
internal fun SQLiteConnection.hasParents(table: SyncedTable, values: Row): Boolean = table.refs.all { ref ->
    val uid = values[ref.column] as String?
    uid == null || !cascades(table, ref) || localId(ref.table, uid) != null
}

/** The row with local ids in place of `uid`s; a link to something that is gone becomes empty. */
private fun SQLiteConnection.localRow(table: SyncedTable, values: Row): Row {
    val local = values.toMutableMap()
    for (ref in table.refs) {
        local[ref.column] = (values[ref.column] as String?)?.let { localId(ref.table, it) }
    }
    (values["citations_json"] as String?)?.let { json ->
        local["citations_json"] =
            mapCitations(json) { cited, uid -> JsonPrimitive(localId(cited, uid) ?: formerId(cited, uid) ?: -1L) }
    }
    return local
}

internal fun SQLiteConnection.write(table: SyncedTable, uid: String, values: Row) {
    val exists = value("SELECT 1 FROM ${table.name} WHERE uid = ?", uid) != null
    val former = table.localId?.takeUnless { exists }?.let { column -> formerId(table.name, uid)?.let { column to it } }
    val row = localRow(table, values) + ("uid" to uid) + listOfNotNull(former)
    val columns = row.keys.toList()
    val args = columns.map { row[it] }
    if (exists) {
        run(
            "UPDATE ${table.name} SET ${columns.joinToString {
                "$it = ?"
            }} WHERE uid = ?",
            *(args + uid).toTypedArray(),
        )
    } else {
        val marks = columns.joinToString { "?" }
        run("INSERT INTO ${table.name} (${columns.joinToString()}) VALUES ($marks)", *args.toTypedArray())
    }
}

private fun SQLiteConnection.applyUpsert(change: Change, values: Row, uid: String): Boolean {
    val table = tableNamed(change.table)
    if (!hasParents(table, values)) return false
    val current = wireRow(table, uid)
    val different = current != values
    if (different) {
        current?.let { keepIfLost(table.name, uid, it, change.base) }
        write(table, uid, values)
    }
    accept(table.name, uid, change.version, deleted = false)
    return different
}

/** Applies one received change; returns whether anything was different, so an echo ends by itself. */
private fun SQLiteConnection.applyOne(change: Change, batch: Batch): Boolean {
    if (change.table == "topic" && unifyTopic(change)) return false
    val uid = resolve(change.table, change.uid)
    val values = change.values ?: return applyDelete(change, uid, batch)
    val applied = change.version > versionOf(change.table, uid) && applyUpsert(change, values, uid)
    return answerUndone(change, uid, batch) || applied
}

/** What arrived in one exchange. */
internal class Batch(changes: List<Change>) {
    private val byRow = changes.associateBy { it.table to it.uid }

    fun change(table: String, uid: String): Change? = byRow[table to uid]

    fun deletion(table: String, uid: String): Change? = change(table, uid)?.takeIf { it.values == null }
}

/** Merges what another device sent, in one transaction and without recording it as a change made here. */
internal fun SQLiteConnection.merge(changes: List<Change>): Int = transaction {
    run("UPDATE sync_state SET applying = 1")
    changes.maxOfOrNull { it.version.stamp }?.let { observe(it) }
    val batch = Batch(changes)
    val applied = changes.count { applyOne(it, batch) }
    // A card made from a question may have arrived before it: the link to the origin is set once all rows exist.
    changes.filter { it.table == "item" && it.values?.get("origin_item_id") != null }.forEach {
        run(
            "UPDATE item SET origin_item_id = ? WHERE uid = ?",
            localId("item", it.values?.get("origin_item_id") as String),
            it.uid,
        )
    }
    recount()
    run("UPDATE sync_state SET applying = 0")
    applied
}
