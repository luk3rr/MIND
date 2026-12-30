/*
 * Filename: JsonCompare.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs

/** The most two real numbers may differ and still count as the same (NFR-3); integers and texts must be equal. */
const val TOLERANCE = 1e-9

private fun isWhole(text: String) = text.toLongOrNull() != null

private fun isNumber(value: JsonPrimitive) =
    value != JsonNull && !value.isString && value.content.toDoubleOrNull() != null

/** What is different between two JSON values, as a path and the two values; `null` when they are the same. */
fun jsonDifference(expected: JsonElement, actual: JsonElement, path: String = ""): String? = when {
    expected is JsonObject && actual is JsonObject -> objectDifference(expected, actual, path)
    expected is JsonArray && actual is JsonArray -> arrayDifference(expected, actual, path)
    expected is JsonPrimitive && actual is JsonPrimitive -> primitiveDifference(expected, actual, path)
    else -> "$path: $expected != $actual"
}

/** A field that is `null` counts as absent: the recordings leave some optional fields out and others null. */
private fun JsonObject.withoutNulls() = filterValues { it != JsonNull }

/**
 * The fields the library added after the recordings were made (folders and tags of the materials, intent
 * 261206-material-folders-tags), and whether a PDF was read (intent 261230-pdf-read-state): the recordings have none of
 * them, so an empty one counts as absent.
 */
private val ADDED_AFTER_RECORDING = setOf("folderId", "folders", "tags", "read")

private fun JsonObject.withoutEmptyAdditions(expected: JsonObject) = JsonObject(
    filterNot { (name, value) ->
        val empty = value == JsonNull || (value is JsonArray && value.isEmpty()) || value == JsonPrimitive(false)
        name in ADDED_AFTER_RECORDING && name !in expected && empty
    },
)

private fun objectDifference(expected: JsonObject, actual: JsonObject, path: String): String? {
    val wanted = expected.withoutNulls()
    val got = actual.withoutEmptyAdditions(expected).withoutNulls()
    if (wanted.keys != got.keys) return "$path: keys ${wanted.keys} != ${got.keys}"
    return wanted.keys.firstNotNullOfOrNull {
        jsonDifference(wanted.getValue(it), got.getValue(it), "$path/$it")
    }
}

private fun arrayDifference(expected: JsonArray, actual: JsonArray, path: String): String? {
    if (expected.size != actual.size) return "$path: ${expected.size} items != ${actual.size}"
    return expected.indices.firstNotNullOfOrNull { jsonDifference(expected[it], actual[it], "$path[$it]") }
}

private fun primitiveDifference(expected: JsonPrimitive, actual: JsonPrimitive, path: String): String? {
    if (!isNumber(expected) || !isNumber(actual)) {
        return if (expected == actual) null else "$path: $expected != $actual"
    }
    if (isWhole(expected.content) && isWhole(actual.content)) {
        return if (expected.content == actual.content) null else "$path: ${expected.content} != ${actual.content}"
    }
    val a = expected.content.toDouble()
    val b = actual.content.toDouble()
    return if (abs(a - b) <= TOLERANCE) null else "$path: $a != $b"
}
