/*
 * Filename: McpItemTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.ReviewIdsInput
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewItemInput
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class ItemRef(val workspaceId: Int, val itemId: Int)

@Serializable
internal data class ItemChange(
    val workspaceId: Int,
    val itemId: Int,
    val front: String? = null,
    val back: String? = null,
    val topic: String? = null,
    val options: List<FeedbackOption>? = null,
    val answer: String? = null,
) {
    val changesNothing get() = listOf(front, back, topic, options, answer).all { it == null }
}

private const val DISCARDED = "discarded"

/** The contract refuses sizes and ids in its constructors; here that becomes an answer to the client. */
internal inline fun <T> McpToolKit.accepted(build: () -> T, use: (T) -> Result<JsonElement>): Result<JsonElement> {
    val built = try {
        build()
    } catch (refused: IllegalArgumentException) {
        return invalid(refused.message.orEmpty())
    }
    return use(built)
}

private suspend fun McpToolKit.item(workspaceId: Int, itemId: Int): Result<ReviewItem> {
    val session = core.openWorkspace(workspaceId)
    if (session is Result.Fail) return session
    return when (val found = core.review.get(ReviewItemInput(workspaceId, itemId))) {
        is Result.Fail -> found
        is Result.Ok -> Result.Ok(found.data.item)
    }
}

private fun McpToolKit.itemJson(item: ReviewItem): JsonElement = json.encodeToJsonElement(ReviewItem.serializer(), item)

private fun McpToolKit.itemAnswer(item: ReviewItem, dry: Boolean): JsonElement = buildJsonObject {
    if (dry) put("dryRun", true)
    put("item", itemJson(item))
}

private suspend fun McpToolKit.updateItem(input: ItemChange, dry: Boolean): Result<JsonElement> {
    if (input.changesNothing) return invalid("Give front, back, topic, options or answer.")
    val item = when (val found = item(input.workspaceId, input.itemId)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    if (item.status == DISCARDED) return invalid("itemId: the item is archived; restore_item first.")
    if (dry) {
        return Result.Ok(
            buildJsonObject {
                put("dryRun", true)
                put("item", itemJson(item))
                put("wouldApply", json.encodeToJsonElement(ItemChange.serializer(), input))
            },
        )
    }
    return accepted({
        ReviewEditInput(
            input.workspaceId,
            input.itemId,
            input.front ?: item.front,
            input.back ?: item.back,
            input.topic,
            input.options,
            input.answer,
        )
    }) { edit -> core.review.edit(edit).map { itemAnswer(it, false) } }
}

/** Archives (the "discard" of the screens) or restores an item, and answers it as it is left. */
private suspend fun McpToolKit.archive(input: ItemRef, restore: Boolean, dry: Boolean): Result<JsonElement> {
    val item = when (val found = item(input.workspaceId, input.itemId)) {
        is Result.Fail -> return found
        is Result.Ok -> found.data
    }
    if (restore != (item.status == DISCARDED)) {
        return invalid(if (restore) "itemId: the item is not archived." else "itemId: the item is already archived.")
    }
    if (dry) return Result.Ok(itemAnswer(item, true))
    val ref = ReviewItemInput(input.workspaceId, input.itemId)
    val done: Result<Any> = when {
        restore -> core.review.restore(ref)
        item.status == "approved" -> core.review.discardApproved(ref)
        else -> core.review.discard(ReviewIdsInput(input.workspaceId, listOf(input.itemId)))
    }
    if (done is Result.Fail) return done
    return item(input.workspaceId, input.itemId).map { itemAnswer(it, false) }
}

internal inline fun <reified I : Any> McpToolKit.writeTool(
    name: String,
    description: String,
    schema: JsonObject,
    crossinline call: suspend (I, Boolean) -> Result<JsonElement>,
): McpTool = McpTool(
    name,
    description,
    schema,
    writes = true,
    preview = { args -> decode<I>(args) { call(it, true) } },
) { args -> decode<I>(args) { call(it, false) } }

private val ITEM = Arg("itemId", INT, "The card or question (see list_items)")

internal fun McpToolKit.itemTools(): List<McpTool> = listOf(
    writeTool<ItemChange>(
        "update_item",
        "Edit a card or a question: only what you give changes; its schedule stays. For a question, front is the " +
            "statement and back the explanation; options is the whole list with the same keys.",
        schemaOf(
            WORKSPACE,
            ITEM,
            Arg("front", STR, "Front or statement", false),
            Arg("back", STR, "Back or explanation", false),
            Arg("topic", STR, "Its topic", false),
            Arg("options", ARR, "Question options {key,text,why}", false, LIST_OF_OBJECTS),
            Arg("answer", STR, "Key of the right option", false),
        ),
    ) { input, dry -> updateItem(input, dry) },
    writeTool<ItemRef>(
        "archive_item",
        "Archive a card or question (the app's discard): it leaves the study, its history stays.",
        schemaOf(WORKSPACE, ITEM),
    ) { input, dry -> archive(input, restore = false, dry = dry) },
    writeTool<ItemRef>(
        "restore_item",
        "Bring an archived card or question back.",
        schemaOf(WORKSPACE, ITEM),
    ) { input, dry -> archive(input, restore = true, dry = dry) },
)
