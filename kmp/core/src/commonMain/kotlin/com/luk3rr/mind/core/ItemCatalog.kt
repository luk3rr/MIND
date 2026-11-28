/*
 * Filename: ItemCatalog.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.store.ItemRow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private const val CATALOG_TEXT = 400

/** Turns a stored item into the row `items:list` answers, as the TypeScript `catalog()` does. */
internal object ItemCatalog {
    fun toInfo(row: ItemRow): ItemInfo {
        val payload = parsePayload(row.payloadJson)
        val question = row.kind == "question"
        return ItemInfo(
            id = row.id,
            kind = row.kind,
            subtype = row.subtype,
            front = text(payload, if (question) "statement" else "front").take(CATALOG_TEXT),
            back = text(payload, if (question) "explanation" else "back").take(CATALOG_TEXT),
            status = row.status,
            topicId = row.topicId,
            topic = row.topic,
            materialId = row.materialId,
            material = row.material,
            edited = row.edited,
            createdAt = row.createdAt,
            origin = row.origin,
            sourceTitle = row.sourceTitle,
            sourcePage = row.sourcePage,
            hasPdf = row.hasPdf,
        )
    }

    private fun parsePayload(json: String): JsonObject = try {
        Json.parseToJsonElement(json).jsonObject
    } catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
        JsonObject(emptyMap())
    }

    /** Like `String(payload[key] ?? "")`: text as is, other values as their JSON text. */
    private fun text(payload: JsonObject, key: String): String {
        val value = payload[key] ?: return ""
        return if (value is JsonPrimitive) value.contentOrNull ?: "" else value.toString()
    }
}
