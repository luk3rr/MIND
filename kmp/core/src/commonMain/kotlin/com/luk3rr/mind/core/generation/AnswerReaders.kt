/*
 * Filename: generation/AnswerReaders.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

// The strict reading of the JSON a model answered: anything of another type is refused.

internal fun invalid(): Nothing = throw IllegalArgumentException("the answer does not follow the schema")

internal fun JsonElement?.asObject(): JsonObject = this as? JsonObject ?: invalid()

internal fun JsonElement?.asList(): List<JsonElement> = this as? JsonArray ?: invalid()

internal fun JsonElement?.asText(): String = (this as? JsonPrimitive)?.takeIf { it.isString }?.content ?: invalid()

internal fun JsonElement?.asNumber(): Double =
    (this as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull ?: invalid()

internal fun JsonElement?.asInt(): Int {
    val number = asNumber()
    return number.toInt().takeIf { it.toDouble() == number } ?: invalid()
}

internal fun JsonElement?.asFlag(): Boolean =
    (this as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull ?: invalid()

/** A member that may be missing or null. */
internal fun <T> JsonElement?.optional(read: (JsonElement) -> T): T? =
    if (this == null || this is JsonNull) null else read(this)

internal fun JsonObject.choice(key: String, allowed: List<String>) =
    this[key].asText().takeIf { it in allowed } ?: invalid()
