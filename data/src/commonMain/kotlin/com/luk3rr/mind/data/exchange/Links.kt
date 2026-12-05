/*
 * Filename: Links.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.rows
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** The members of a citation that are local numbers, and what they number. */
private val CITED = mapOf("chunkId" to "chunk", "materialId" to "material")

/** The number a citation holds when what it cited is no longer in the database. */
private const val GONE = 0L

/** Translates values between the local form, where rows are numbers, and the form that travels. */
internal class Links(private val driver: SqlDriver) {
    /** A row that is pointed at and is not here. */
    object Missing

    private fun uidOf(entity: String, id: Long): String? =
        driver.rows("SELECT uid FROM $entity WHERE id = ?", listOf(id)) { Columns(it).text() }.firstOrNull()

    fun localId(entity: String, uid: String): Long? =
        driver.rows("SELECT id FROM $entity WHERE uid = ?", listOf(uid)) { Columns(it).long() }.firstOrNull()

    fun toWire(kind: Kind, cursor: SqlCursor, index: Int): JsonElement = when (kind) {
        Kind.Text -> JsonPrimitive(cursor.getString(index))
        Kind.Whole -> JsonPrimitive(cursor.getLong(index))
        Kind.Real -> JsonPrimitive(cursor.getDouble(index))
        is Kind.Ref -> JsonPrimitive(cursor.getLong(index)?.let { uidOf(kind.entity, it) })
        Kind.Citations -> citationsToWire(checkNotNull(cursor.getString(index)))
        Kind.Origin -> JsonPrimitive(cursor.getString(index)?.takeIf { it.isNotEmpty() })
    }

    /** The value to store, or [Missing]. */
    fun toLocal(kind: Kind, value: JsonElement): Any? = when (kind) {
        Kind.Text -> value.text()
        Kind.Whole -> value.whole()
        Kind.Real -> value.real()
        is Kind.Ref -> value.text()?.let { localId(kind.entity, it) ?: Missing }
        Kind.Citations -> citationsToLocal(value)
        Kind.Origin -> value.text().orEmpty()
    }

    private fun citationsToWire(stored: String): JsonElement = mapCitations(Json.parseToJsonElement(stored)) {
            entity,
            number,
        ->
        JsonPrimitive(number.whole()?.let { uidOf(entity, it) })
    }

    private fun citationsToLocal(value: JsonElement): Any {
        var missing = false
        val local = mapCitations(value) { entity, uid ->
            val id = uid.text()?.let { cited -> localId(entity, cited).also { missing = missing || it == null } }
            JsonPrimitive(id ?: GONE)
        }
        return if (missing) Missing else local.toString()
    }

    private fun mapCitations(citations: JsonElement, translate: (String, JsonElement) -> JsonElement): JsonElement =
        JsonArray(
            citations.jsonArray.map { citation ->
                JsonObject(
                    citation.jsonObject.mapValues { (name, value) ->
                        val entity = CITED[name]
                        if (entity == null || value == JsonNull) value else translate(entity, value)
                    },
                )
            },
        )
}
