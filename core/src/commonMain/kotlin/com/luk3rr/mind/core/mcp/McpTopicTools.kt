/*
 * Filename: McpTopicTools.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.BulkInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val ITEM_IDS = JsonObject(mapOf("items" to JsonObject(mapOf("type" to JsonPrimitive("integer")))))
private val NULLABLE_TEXT =
    JsonObject(mapOf("type" to JsonArray(listOf(JsonPrimitive("string"), JsonPrimitive("null")))))

@Serializable
internal data class TopicNew(val workspaceId: Int, val name: String)

@Serializable
internal data class TopicName(val workspaceId: Int, val topicId: Int, val name: String)

@Serializable
internal data class ItemsTopic(val workspaceId: Int, val itemIds: List<Int>, val topic: String?)

private suspend fun McpToolKit.setTopic(input: ItemsTopic, dry: Boolean): Result<JsonElement> {
    val session = core.openWorkspace(input.workspaceId)
    if (session is Result.Fail) return session
    val known = when (val listed = core.listItems(input.workspaceId)) {
        is Result.Fail -> return listed
        is Result.Ok -> listed.data.items.map { it.id }.toSet()
    }
    val missing = input.itemIds.firstOrNull { it !in known }
    if (missing != null) return invalid("itemIds: there is no item $missing in this workspace.")
    return accepted({ BulkInput(input.workspaceId, input.itemIds, BulkAction.TOPIC, input.topic) }) { bulk ->
        if (dry) {
            Result.Ok(
                buildJsonObject {
                    put("dryRun", true)
                    put("wouldApply", json.encodeToJsonElement(ItemsTopic.serializer(), input))
                },
            )
        } else {
            core.review.bulk(bulk).map { done -> buildJsonObject { put("changed", done.changed) } }
        }
    }
}

private fun McpToolKit.topicJson(topic: TopicInfo): JsonElement = buildJsonObject {
    put("topic", json.encodeToJsonElement(TopicInfo.serializer(), topic))
}

private suspend fun McpToolKit.createTopic(input: TopicNew, dry: Boolean): Result<JsonElement> {
    val session = core.openWorkspace(input.workspaceId)
    if (session is Result.Fail) return session
    if (dry) {
        val name = input.name.trim()
        val listed = core.topics.list(WorkspaceOnlyInput(input.workspaceId))
        val taken = (listed as? Result.Ok)?.data?.topics.orEmpty().any { it.name.equals(name, ignoreCase = true) }
        return if (name.isEmpty() || taken) {
            invalid("name: empty or already in use.")
        } else {
            Result.Ok(wouldWrite("create_topic", json.encodeToJsonElement(TopicNew.serializer(), input) as JsonObject))
        }
    }
    return core.topics.create(input.workspaceId, input.name).map { topicJson(it) }
}

private suspend fun McpToolKit.renameTopic(input: TopicName, dry: Boolean): Result<JsonElement> {
    val session = core.openWorkspace(input.workspaceId)
    if (session is Result.Fail) return session
    return accepted({ TopicRenameInput(input.workspaceId, input.topicId, input.name) }) { rename ->
        if (dry) {
            Result.Ok(wouldWrite("rename_topic", json.encodeToJsonElement(TopicName.serializer(), input) as JsonObject))
        } else {
            core.topics.rename(rename).map { topicJson(it) }
        }
    }
}

internal fun McpToolKit.topicTools(): List<McpTool> = listOf(
    writeTool<TopicNew>(
        "create_topic",
        "Add a topic with no items yet.",
        schemaOf(WORKSPACE, Arg("name", STR, "Its name")),
    ) { input, dry -> createTopic(input, dry) },
    writeTool<TopicName>(
        "rename_topic",
        "Rename a topic.",
        schemaOf(WORKSPACE, Arg("topicId", INT, "The topic (see list_topics)"), Arg("name", STR, "Its new name")),
    ) { input, dry -> renameTopic(input, dry) },
    writeTool<ItemsTopic>(
        "set_items_topic",
        "Move cards and questions to a topic (created when new); topic null takes them out of their topic.",
        schemaOf(
            WORKSPACE,
            Arg("itemIds", ARR, "The items", true, ITEM_IDS),
            Arg("topic", STR, "The topic name, or null", true, NULLABLE_TEXT),
        ),
    ) { input, dry -> setTopic(input, dry) },
)
