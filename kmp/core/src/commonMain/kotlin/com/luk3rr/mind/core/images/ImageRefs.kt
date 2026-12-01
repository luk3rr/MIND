/*
 * Filename: images/ImageRefs.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.images

import com.luk3rr.mind.core.text.trimJs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val MAX_IMAGES_PER_FIELD = 200
private const val MAX_ALT = 300
private val HASH = Regex("^[0-9a-f]{64}$")

/** The fields of an item that may carry pictures. */
internal val IMAGE_FIELDS =
    setOf("front", "back", "statement", "explanation", "option.A", "option.B", "option.C", "option.D", "option.E")

private fun validRef(ref: JsonElement): Boolean {
    val obj = ref as? JsonObject ?: return false
    if (!obj.keys.all { it == "hash" || it == "source" || it == "alt" }) return false
    val hash = (obj["hash"] as? JsonPrimitive)?.takeIf { it.isString }?.content
    val source = obj["source"]?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content ?: return false }
    val alt = obj["alt"]?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content ?: return false }
    return hash != null && HASH.matches(hash) && (source == null || HASH.matches(source)) &&
        (alt == null || alt.length <= MAX_ALT)
}

/** True when [images] has the shape of the contract: known fields, each a list of at most 200 valid references. */
fun validImages(images: JsonElement?): Boolean {
    if (images == null) return true
    val obj = images as? JsonObject ?: return false
    return obj.all { (field, refs) ->
        field in IMAGE_FIELDS && refs is JsonArray && refs.size <= MAX_IMAGES_PER_FIELD && refs.all(::validRef)
    }
}

/** Every hash an `images` map points to, including the originals of adjusted images, in order of appearance. */
fun hashesOf(images: JsonObject?): List<String> {
    val found = LinkedHashSet<String>()
    images?.values?.forEach { refs ->
        (refs as? JsonArray)?.forEach { ref ->
            val obj = ref as? JsonObject ?: return@forEach
            (obj["hash"] as? JsonPrimitive)?.content?.let(found::add)
            (obj["source"] as? JsonPrimitive)?.content?.let(found::add)
        }
    }
    return found.toList()
}

/** A reference with its keys in the order the contract schema writes them: hash, source, alt. */
private fun orderedRef(ref: JsonElement): JsonElement {
    val obj = ref as? JsonObject ?: return ref
    return JsonObject(listOf("hash", "source", "alt").mapNotNull { key -> obj[key]?.let { key to it } }.toMap())
}

/** The map without empty fields (references in schema order), or `null` when nothing is left. */
fun cleanImages(images: JsonObject?): JsonObject? {
    val kept = images?.filter { (it.value as? JsonArray)?.isNotEmpty() == true }.orEmpty()
    return if (kept.isEmpty()) {
        null
    } else {
        JsonObject(
            kept.mapValues { (_, refs) ->
                JsonArray((refs as JsonArray).map(::orderedRef))
            },
        )
    }
}

/** True when [field] of the item carries at least one picture. */
internal fun JsonObject?.hasImages(field: String): Boolean = (this?.get(field) as? JsonArray)?.isNotEmpty() == true

/** The text a rule that asks for "something in the field" should see: the text, or a stand-in for a picture. */
internal fun textOrImage(text: String, images: JsonObject?, field: String) =
    if (trimJs(text).isEmpty() && images.hasImages(field)) "[imagem]" else text
