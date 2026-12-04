/*
 * Filename: SpikeMerge.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import kotlinx.serialization.json.JsonPrimitive

/** The row with local ids in place of `uid`s; a link to something that is gone becomes empty. */
private fun SQLiteConnection.localRow(table: SyncedTable, values: Row): Row {
    val local = values.toMutableMap()
    for (ref in table.refs) {
        local[ref.column] = (values[ref.column] as String?)?.let { localId(ref.table, it) }
    }
    (values["citations_json"] as String?)?.let { json ->
        local["citations_json"] =
            mapCitations(json) { cited, uid ->
                JsonPrimitive(localId(cited, uid) ?: formerId(cited, uid) ?: reserveId(cited, uid))
            }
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
    val current = wireRow(table, uid)
    val different = current != values
    if (different) {
        current?.let { keepIfLost(table.name, uid, it, change.base) }
        write(table, uid, values)
    }
    accept(table.name, uid, change.version, deleted = false)
    return different
}

/** Applies a row that arrived, or its latest version that is already here; `null` when it has to wait. */
private fun SQLiteConnection.applyRow(change: Change, values: Row, uid: String, batch: Batch): Boolean? {
    val newer = change.version > versionOf(change.table, uid)
    val parents = if (newer) parentsOf(change, values) else Parents.READY
    val seen = baseOf(change.table, uid)
    return if (parents == Parents.NOT_YET) {
        null
    } else {
        val applied = newer && parents == Parents.READY && applyUpsert(change, values, uid)
        answerUndone(change, uid, seen, batch) || applied
    }
}

/** Applies one received change; `null` when it has to wait for another one. */
private fun SQLiteConnection.applyOne(change: Change, batch: Batch): Boolean? {
    val unified = if (change.table == "topic") unifyTopic(change) else null
    val uid = resolve(change.table, change.uid)
    val values = change.values
    return when {
        unified != null -> unified
        values == null -> keepUnified(change, uid, batch) ?: applyDelete(change, uid, batch)
        else -> applyRow(change, values, uid, batch)
    }
}

/** What arrived in one exchange. */
internal class Batch(changes: List<Change>) {
    private val byRow = changes.associateBy { it.table to it.uid }

    fun change(table: String, uid: String): Change? = byRow[table to uid]

    fun deletion(table: String, uid: String): Change? = change(table, uid)?.takeIf { it.values == null }
}

/** How many rows an exchange changed here, and how many of its changes could not be applied yet. */
internal data class Merged(val applied: Int, val waiting: Int)

/**
 * Merges what another device sent, in one transaction and without recording it as a change made here. What arrives
 * before a row it points at is tried again after the others; if that row is not in the exchange, it is left waiting.
 */
internal fun SQLiteConnection.merge(changes: List<Change>): Merged = transaction {
    run("UPDATE sync_state SET applying = 1")
    changes.maxOfOrNull { it.version.stamp }?.let { observe(it) }
    val batch = Batch(changes)
    var pending = changes
    var applied = 0
    do {
        val before = pending.size
        pending = pending.filter { change ->
            val done = applyOne(change, batch)
            if (done == true) applied++
            done == null
        }
    } while (pending.size < before)
    if (changes.isNotEmpty()) recount()
    run("UPDATE sync_state SET applying = 0")
    Merged(applied, pending.size)
}
