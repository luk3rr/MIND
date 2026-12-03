/*
 * Filename: PictureRefs.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.contract.ImageRef
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** The most characters of the description of a picture. */
internal const val MAX_ALT = 300

/** The pictures of [field] of an item, in display order (the `images` map of the contract). */
internal fun picturesOf(images: JsonObject?, field: String): List<ImageRef> =
    (images?.get(field) as? JsonArray).orEmpty().mapNotNull {
        val ref = it.jsonObject
        fun text(key: String) = (ref[key] as? JsonPrimitive)?.content
        text("hash")?.let { hash -> ImageRef(hash, text("source"), text("alt")) }
    }

/** [images] with [refs] as the pictures of [field]; a field left with none is dropped. */
internal fun withPictures(images: JsonObject, field: String, refs: List<ImageRef>): JsonObject {
    if (refs.isEmpty()) return JsonObject(images - field)
    // What a reference does not have is left out, so it is written as the contract reads it.
    return JsonObject(images + (field to JsonArray(refs.map { Json.encodeToJsonElement(ImageRef.serializer(), it) })))
}

/** [images] with [picture] at the end of [field]. */
internal fun withPicture(images: JsonObject, field: String, picture: ImageRef): JsonObject =
    withPictures(images, field, picturesOf(images, field) + picture)

/** [list] with the element at [from] moved to [to]. */
internal fun <T> moved(list: List<T>, from: Int, to: Int): List<T> =
    list.toMutableList().apply { add(to, removeAt(from)) }

/** [list] with the element at [index] changed. */
internal fun <T> changed(list: List<T>, index: Int, edit: (T) -> T): List<T> =
    list.mapIndexed { at, value -> if (at == index) edit(value) else value }
