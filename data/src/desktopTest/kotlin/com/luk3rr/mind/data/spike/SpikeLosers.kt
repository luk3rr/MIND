/*
 * Filename: SpikeLosers.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

internal fun encode(row: Row): String = JsonObject(
    row.mapValues { (_, value) ->
        when (value) {
            null -> JsonNull
            is Number -> JsonPrimitive(value)
            else -> JsonPrimitive(value.toString())
        }
    },
).toString()

private fun decode(json: String): Row = Json.parseToJsonElement(json).jsonObject.mapValues { (_, element) ->
    if (element is JsonNull) {
        null
    } else {
        val value = element.jsonPrimitive
        if (value.isString) value.content else value.longOrNull ?: value.content.toDouble()
    }
}

/** A version made here that the other device had not seen when it replaced or deleted it. */
internal data class Loser(val id: Long, val table: String, val uid: String, val row: Row)

/**
 * Keeps the row [current] when it is about to be lost to a change based on [base] (`null` when the other device
 * never had the row). Only what was written here and not seen there is a real conflict (FR-6).
 */
internal fun SQLiteConnection.keepIfLost(table: String, uid: String, current: Row, base: Version?) {
    val version = versionOf(table, uid)
    if (!tableNamed(table).listsLosers || version.device != deviceName() || version == base) return
    run(
        "INSERT INTO sync_loser (tbl, uid, row_json, stamp, device) VALUES (?, ?, ?, ?, ?)",
        table,
        uid,
        encode(current),
        version.stamp,
        version.device,
    )
}

internal fun SQLiteConnection.losers(): List<Loser> = rows("SELECT * FROM sync_loser ORDER BY id").map {
    Loser(
        it.getValue("id") as Long,
        it.getValue("tbl") as String,
        it.getValue("uid") as String,
        decode(it.getValue("row_json") as String),
    )
}

/** Whether another topic has taken the name that the lost version would bring back. */
private fun SQLiteConnection.nameTaken(loser: Loser): Boolean = loser.table == "topic" &&
    value("SELECT 1 FROM topic WHERE lower(name) = lower(?) AND uid != ?", loser.row["name"], loser.uid) != null

/**
 * Brings a lost version back as a new change made here; `false` when what it belongs to is gone, or when its name
 * now belongs to another topic.
 */
internal fun SQLiteConnection.restore(loser: Loser): Boolean = transaction {
    val table = tableNamed(loser.table)
    val possible = hasParents(table, loser.row) && !nameTaken(loser)
    if (possible) {
        write(table, loser.uid, loser.row)
        recount()
        run("DELETE FROM sync_loser WHERE id = ?", loser.id)
    }
    possible
}
