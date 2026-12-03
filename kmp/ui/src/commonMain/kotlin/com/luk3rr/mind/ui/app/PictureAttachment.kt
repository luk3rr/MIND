/*
 * Filename: PictureAttachment.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewItemInput
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** A field of an item that takes pictures: its name in the item and what the person reads. */
data class PictureField(val name: String, val label: String)

/** The fields of [item] that take pictures, in the order they are read. */
internal fun pictureFields(item: ReviewItem): List<PictureField> {
    if (item.kind == "card") return listOf(PictureField("front", "Frente"), PictureField("back", "Verso"))
    val options = item.options.map { PictureField("option.${it.key}", "Alternativa ${it.key}") }
    return listOf(PictureField("statement", "Enunciado")) + options + PictureField("explanation", "Comentário")
}

/** [images] with [picture] at the end of [field]. */
internal fun withPicture(images: JsonObject, field: String, picture: ImageRef): JsonObject {
    val current = images[field] as? JsonArray ?: JsonArray(emptyList())
    val added = Json.encodeToJsonElement(ImageRef.serializer(), picture)
    return JsonObject(images + (field to JsonArray(current + added)))
}

/** Puts a picture that already exists at the end of a field of an item that is already saved. */
class PictureAttachment(private val core: CoreApi, private val workspaceId: Int, private val picture: ImageRef) {
    private var all: List<ItemInfo>? by mutableStateOf(null)

    /** What the person typed to find the item. */
    var query by mutableStateOf("")
    var chosen: ReviewItem? by mutableStateOf(null)
        private set
    var field: String? by mutableStateOf(null)
    var problem: String? by mutableStateOf(null)
        private set
    var saving by mutableStateOf(false)
        private set

    val loaded: Boolean get() = all != null

    val empty: Boolean get() = all?.isEmpty() == true

    /** The items that can receive the picture and hold what was typed. */
    val items: List<ItemInfo>
        get() = all.orEmpty().filter { it.front.contains(query.trim(), ignoreCase = true) }

    suspend fun load() {
        when (val result = core.listItems(workspaceId)) {
            is Result.Ok -> all = result.data.items.filter { it.status != "discarded" }
            is Result.Fail -> problem = result.error.message
        }
    }

    private suspend fun read(itemId: Int): ReviewItem? =
        when (val result = core.review.get(ReviewItemInput(workspaceId, itemId))) {
            is Result.Ok -> result.data.item

            is Result.Fail -> {
                problem = result.error.message
                null
            }
        }

    suspend fun choose(itemId: Int) {
        problem = null
        chosen = read(itemId)
        field = chosen?.let { pictureFields(it).first().name }
    }

    /** Back to the list of items. */
    fun chooseAnother() {
        chosen = null
        field = null
        problem = null
    }

    /** Saves the item with the picture; `true` when it was saved. */
    suspend fun attach(): Boolean {
        val itemId = chosen?.id ?: return false
        val target = field ?: return false
        saving = true
        problem = null
        // The item is read again, so what changed since it was chosen is not lost.
        val saved = read(itemId)?.let { save(it, withPicture(it.images, target, picture)) } ?: false
        saving = false
        return saved
    }

    private suspend fun save(item: ReviewItem, images: JsonObject): Boolean {
        val input = ReviewEditInput(workspaceId, item.id, item.front, item.back, item.topic, images = images)
        val result = core.review.edit(input)
        if (result is Result.Fail) {
            problem =
                result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
        }
        return result is Result.Ok
    }
}
