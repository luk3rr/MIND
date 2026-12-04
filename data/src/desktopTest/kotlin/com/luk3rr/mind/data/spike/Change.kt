/*
 * Filename: Change.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * One row as it travels: references are `uid`s. [values] is `null` for a deleted row. [base] is the version from the
 * other device that this one was written over. [undone] is a delete that the sender replaced with this row.
 */
internal data class Change(
    val table: String,
    val uid: String,
    val values: Row?,
    val version: Version,
    val base: Version,
    val undone: Version = Version.ORIGINAL,
)

private val CITED = mapOf("chunkId" to "chunk", "materialId" to "material")

/** The citations of a chat answer hold local ids inside JSON; [translate] maps one of them. */
internal fun mapCitations(json: String, translate: (table: String, id: String) -> JsonPrimitive): String {
    val cited = Json.parseToJsonElement(json).jsonArray.map { citation ->
        JsonObject(
            citation.jsonObject.mapValues { (field, value) ->
                CITED[field]?.let { translate(it, value.jsonPrimitive.content) } ?: value
            },
        )
    }
    return JsonArray(cited).toString()
}

/** The `uid` of a local number, also of a row that was deleted: the JSON of old answers may still cite it. */
private fun SQLiteConnection.uidOf(table: String, id: Any?): String? =
    value("SELECT uid FROM $table WHERE id = ?", id) as String?
        ?: value("SELECT uid FROM sync_gone WHERE tbl = ? AND id = ?", table, id) as String?

/** The row of [uid] as it travels, or `null` when it is not there. */
internal fun SQLiteConnection.wireRow(table: SyncedTable, uid: String): Row? {
    val row = rows("SELECT * FROM ${table.name} WHERE uid = ?", uid).firstOrNull() ?: return null
    val travelling = row.filterKeys { it != table.localId && it !in table.local && it != "uid" }.toMutableMap()
    for (ref in table.refs) {
        travelling[ref.column] = travelling[ref.column]?.let { uidOf(ref.table, it) }
    }
    (travelling["citations_json"] as String?)?.let { json ->
        travelling["citations_json"] = mapCitations(json) { cited, id -> JsonPrimitive(uidOf(cited, id) ?: id) }
    }
    return travelling
}

/** What changed after the local sequence [since], in the order the tables can be created. */
internal fun SQLiteConnection.changesSince(since: Long): List<Change> = SYNCED.flatMap { table ->
    rows("SELECT * FROM sync_row WHERE tbl = ? AND seq > ? ORDER BY seq", table.name, since).map {
        val uid = it.getValue("uid") as String
        val values = wireRow(table, uid)
        Change(
            table.name,
            uid,
            values,
            Version(it.getValue("stamp") as Long, it.getValue("device") as String),
            Version(it.getValue("base_stamp") as Long, it.getValue("base_device") as String),
            if (values == null) Version.ORIGINAL else undoneBy(table.name, uid),
        )
    }
}

internal fun SQLiteConnection.sequence(): Long = value("SELECT seq FROM sync_state") as Long

/** Everything the workspace holds, as it would travel: two replicas that converged give the same result. */
internal fun SQLiteConnection.contents(): Map<String, Row> = SYNCED.flatMap { table ->
    rows("SELECT uid FROM ${table.name}").map {
        val uid = it.getValue("uid") as String
        "${table.name}/$uid" to checkNotNull(wireRow(table, uid))
    }
}.toMap()
