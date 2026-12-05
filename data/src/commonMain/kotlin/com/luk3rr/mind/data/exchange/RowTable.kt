/*
 * Filename: RowTable.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.sync.RowChange
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.run
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** A row of this database as it would travel, with the position of its last change here (`0` when it has none). */
internal data class StoredRow(val seq: Long, val change: RowChange)

/** Reads and writes the rows of one synced table in the form they travel in. */
internal class RowTable(private val driver: SqlDriver, val rules: EntityRules, private val links: Links) {
    private val identityColumn = when (val identity = rules.identity) {
        is Identity.Own -> identity.column
        is Identity.OfParent -> identity.column
    }

    private val uidExpression = when (val identity = rules.identity) {
        is Identity.Own -> "t.${identity.column}"
        is Identity.OfParent -> "(SELECT p.uid FROM ${identity.entity} p WHERE p.id = t.${identity.column})"
    }

    private val select = "SELECT $uidExpression, c.seq, c.stamp, c.device, " +
        rules.columns.joinToString { "t.${it.name}" } +
        " FROM ${rules.table} t "

    private fun joinChange(kind: String) =
        "$kind JOIN change c ON c.entity = '${rules.table}' AND c.uid = $uidExpression"

    private val filter = rules.onlyWhere?.let { "($it)" } ?: "1"

    /** Every row of the table that travels. */
    fun all(): List<StoredRow> = driver.rows("$select ${joinChange("LEFT")} WHERE $filter", map = ::read)

    /** The rows changed after [since], leaving out the changes written by [except]. */
    fun changedSince(since: Long, except: String): List<StoredRow> = driver.rows(
        "$select ${joinChange("INNER")} WHERE c.seq > ? AND c.device != ? AND $filter ORDER BY c.seq",
        listOf(since, except),
        ::read,
    )

    fun find(uid: String): StoredRow? {
        val where = when (val identity = rules.identity) {
            is Identity.Own -> "t.${identity.column} = ?"
            is Identity.OfParent -> "t.${identity.column} = (SELECT p.id FROM ${identity.entity} p WHERE p.uid = ?)"
        }
        return driver.rows("$select ${joinChange("LEFT")} WHERE $where", listOf(uid), ::read).firstOrNull()
    }

    private fun read(cursor: SqlCursor): StoredRow {
        val uid = checkNotNull(cursor.getString(0))
        val values = rules.columns.mapIndexed { index, column ->
            column.name to links.toWire(column.kind, cursor, FIRST_VALUE + index)
        }.toMap()
        val change = RowChange(
            rules.table,
            uid,
            cursor.getLong(STAMP_AT) ?: 0,
            cursor.getString(DEVICE_AT).orEmpty(),
            JsonObject(values),
        )
        return StoredRow(cursor.getLong(SEQ_AT) ?: 0, change)
    }

    /**
     * Writes the row of [change], new or over the one that is [here]. Answers `false`, writing nothing, while a row it
     * points to is not in this database.
     */
    fun write(change: RowChange, here: StoredRow?): Boolean {
        val identity = rules.identity
        val key: Any? = when (identity) {
            is Identity.Own -> change.uid
            is Identity.OfParent -> links.localId(identity.entity, change.uid)
        }
        val columns = mutableListOf<String>()
        val values = mutableListOf<Any?>()
        var complete = key != null
        for (column in rules.columns) {
            val wire = change.values.getValue(column.name)
            // A review that says nowhere keeps what this database already holds for it.
            if (column.kind == Kind.Origin && wire == JsonNull && here != null) continue
            val local = links.toLocal(column.kind, wire)
            complete = complete && local != Links.Missing
            columns += column.name
            values += local
        }
        if (complete) {
            if (here == null) {
                val marks = List(columns.size + 1) { "?" }.joinToString()
                driver.run(
                    "INSERT INTO ${rules.table} ($identityColumn, ${columns.joinToString()}) VALUES ($marks)",
                    listOf(key) + values,
                )
            } else {
                driver.run(
                    "UPDATE ${rules.table} SET ${columns.joinToString { "$it = ?" }} WHERE $identityColumn = ?",
                    values + key,
                )
            }
        }
        return complete
    }

    private companion object {
        const val SEQ_AT = 1
        const val STAMP_AT = 2
        const val DEVICE_AT = 3
        const val FIRST_VALUE = 4
    }
}

internal fun JsonElement.whole(): Long? = (this as? JsonPrimitive)?.longOrNull

internal fun JsonElement.real(): Double? = (this as? JsonPrimitive)?.doubleOrNull

internal fun JsonElement.text(): String? = (this as? JsonPrimitive)?.contentOrNull
