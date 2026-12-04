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

/**
 * Two topics with the same name are one (ADR-6): the smaller `uid` stays, and the other becomes an alias of it, so
 * references that arrive with either one find the same row.
 */
private fun SQLiteConnection.unifyTopic(change: Change): Boolean {
    val name = change.values?.get("name") ?: return false
    val twin = value("SELECT uid FROM topic WHERE lower(name) = lower(?) AND uid != ?", name, change.uid) as String?
        ?: return false
    val kept = minOf(twin, change.uid)
    val gone = maxOf(twin, change.uid)
    if (twin == gone) run("UPDATE topic SET uid = ?, name = ? WHERE uid = ?", kept, name, gone)
    run("DELETE FROM sync_row WHERE tbl = 'topic' AND uid = ?", gone)
    run("INSERT OR REPLACE INTO sync_alias VALUES ('topic', ?, ?)", gone, kept)
    return true
}

private fun SQLiteConnection.localRow(table: SyncedTable, values: Row): Row {
    val local = values.toMutableMap()
    for (ref in table.refs) {
        local[ref.column] = (values[ref.column] as String?)?.let { uid ->
            if (ref.column == "origin_item_id") localId(ref.table, uid) else checkNotNull(localId(ref.table, uid))
        }
    }
    (values["citations_json"] as String?)?.let { json ->
        local["citations_json"] = mapCitations(json) { cited, uid -> JsonPrimitive(localId(cited, uid) ?: -1L) }
    }
    return local
}

private fun SQLiteConnection.write(table: SyncedTable, uid: String, values: Row) {
    val row = localRow(table, values) + ("uid" to uid)
    val columns = row.keys.toList()
    val exists = value("SELECT 1 FROM ${table.name} WHERE uid = ?", uid) != null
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

/** Applies one received change; returns whether anything was different, so an echo ends by itself. */
private fun SQLiteConnection.applyOne(change: Change, from: String): Boolean {
    val table = tableNamed(change.table)
    val values = change.values ?: return false
    if (table.name == "topic" && unifyTopic(change)) return false
    val uid = resolve(table.name, change.uid)
    if (wireRow(table, uid) == values) return false
    write(table, uid, values)
    run("UPDATE sync_state SET seq = seq + 1")
    run("INSERT OR REPLACE INTO sync_row SELECT ?, ?, seq, ?, 0 FROM sync_state", table.name, uid, from)
    return true
}

/** Merges what another device sent, in one transaction and without recording it as a change made here. */
internal fun SQLiteConnection.merge(changes: List<Change>, from: String): Int = transaction {
    run("UPDATE sync_state SET applying = 1")
    val applied = changes.count { applyOne(it, from) }
    // A card made from a question may have arrived before it: the link to the origin is set once all rows exist.
    changes.filter { it.table == "item" && it.values?.get("origin_item_id") != null }.forEach {
        run(
            "UPDATE item SET origin_item_id = ? WHERE uid = ?",
            localId("item", it.values?.get("origin_item_id") as String),
            it.uid,
        )
    }
    run("UPDATE sync_state SET applying = 0")
    applied
}
