/*
 * Filename: McpServerTest.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.openCore
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_700_000_000_000L

private const val OTHER_CARD = """{"kind":"card","subtype":"qa","front":"Outra?","back":"Sim"}"""
private const val CARD = """{"kind":"card","subtype":"qa","front":"Capital da França?","back":"Paris"}"""
private val RESTORES =
    setOf("restore_plan_task", "restore_plan_subject", "restore_workspace", "restore_item")

class McpServerTest {
    private val log = mutableListOf<McpLogEntry>()
    private var readOnly = false
    private var writes = 0
    private var clock = NOW

    private val workspace = MemoryWorkspace()

    private suspend fun server(): McpServer {
        val core = openCore(workspace)
        return McpServer(McpToolbox(core), "1.0.0", { readOnly }, { log += it }, { clock }) { writes++ }
    }

    private suspend fun McpServer.ask(method: String, params: String = "{}"): JsonObject =
        Json.parseToJsonElement(handle("""{"jsonrpc":"2.0","id":1,"method":"$method","params":$params}""")!!)
            .jsonObject

    private suspend fun McpServer.call(tool: String, arguments: String): JsonObject =
        ask("tools/call", """{"name":"$tool","arguments":$arguments}""")["result"]!!.jsonObject

    private fun JsonObject.text() = this["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content

    private fun JsonObject.isError() = this["isError"]!!.jsonPrimitive.boolean

    @Test
    fun theListOfToolsIsClosedAndHasNothingThatDeletesSynchronizesOrSpends() = runTest {
        val names = server().visibleTools().map { it.name }.toSet()
        assertEquals(
            setOf(
                "list_workspaces", "list_items", "get_card", "list_topics", "list_materials", "material_chunks",
                "search_library", "study_today", "study_summary", "study_next", "review_runs", "review_list",
                "notebook_errors", "study_plan", "reading_log",
                "reading_pace", "card_progress", "study_time",
                "due_reviews", "study_accuracy", "create_item", "study_rate", "notebook_make_card",
                "create_plan_subject", "import_material_url", "import_material_text", "server_info",
                "list_plan_subjects", "list_plan_tasks", "get_plan_task", "rename_plan_subject", "archive_plan_subject",
                "restore_plan_subject", "create_plan_lane", "create_plan_task", "create_plan_tasks", "update_plan_task",
                "move_plan_task", "reorder_plan_tasks", "complete_plan_task", "archive_plan_task", "restore_plan_task",
                "set_plan_subject_prefix", "search_link_targets", "add_plan_task_links",
                "create_workspace", "rename_workspace", "archive_workspace", "restore_workspace",
                "set_material_tags", "add_material_tags", "remove_material_tags", "set_plan_subject_workspace",
                "import_material_file", "import_materials_dir", "reorder_plan_subjects",
                "set_current_plan_subject", "advance_plan_queue", "complete_plan_subject", "return_plan_subject",
                "update_plan_tasks", "archive_plan_tasks",
                "rename_plan_tag", "list_plan_tags", "rename_plan_lane", "archive_plan_lane", "reorder_plan_lanes",
                "mark_material_read", "rename_material", "move_material", "create_topic", "rename_topic",
                "set_items_topic",
                "update_item", "archive_item", "restore_item",
                "list_collections", "create_collection", "rename_collection", "add_workspace_to_collection",
                "remove_workspace_from_collection",
                "get_plan_task_history", "list_plan_history", "list_plan_flow",
            ),
            names,
        )
        val forbidden = listOf("delete", "remove", "sync", "backup", "generate", "key", "setting", "pair")
        // Taking a tag or a collection away only marks it, and it can be written again.
        val marking = setOf("remove_material_tags", "remove_workspace_from_collection")
        assertTrue((names - marking).none { name -> forbidden.any { it in name } })
        assertEquals(
            RESTORES,
            names.filter { "restore" in it }.toSet(),
        )
    }

    @Test
    fun initializeAnswersWithTheVersionAndTheToolsCapability() = runTest {
        val result = server().ask("initialize", """{"protocolVersion":"2025-06-18"}""")["result"]!!.jsonObject
        assertEquals("2025-06-18", result["protocolVersion"]!!.jsonPrimitive.content)
        assertEquals("mind", result["serverInfo"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        assertTrue("tools" in result["capabilities"]!!.jsonObject)
        val unknown = server().ask("initialize", """{"protocolVersion":"1999-01-01"}""")["result"]!!.jsonObject
        assertEquals("2025-11-25", unknown["protocolVersion"]!!.jsonPrimitive.content)
    }

    @Test
    fun aNotificationHasNoAnswerAndBrokenInputGetsAnError() = runTest {
        val server = server()
        assertNull(server.handle("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
        assertEquals(
            -32_700,
            Json.parseToJsonElement(
                server.handle("{")!!,
            ).jsonObject["error"]!!.jsonObject["code"]!!.jsonPrimitive.content.toInt(),
        )
        assertEquals(-32_601, server.ask("nothing")["error"]!!.jsonObject["code"]!!.jsonPrimitive.content.toInt())
        assertEquals(
            -32_602,
            server.ask(
                "tools/call",
                """{"name":"delete_everything"}""",
            )["error"]!!.jsonObject["code"]!!.jsonPrimitive.content.toInt(),
        )
    }

    @Test
    fun anItemCreatedThroughTheServerShowsUpInTheWorkspaceAsManual() = runTest {
        val server = server()
        val created = server.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        assertFalse(created.isError(), created.text())
        val stored = workspace.authored.single()
        assertEquals("manual", stored.origin)
        assertTrue("Capital da França?" in stored.payloadJson)
    }

    @Test
    fun theClientCannotChooseTheOriginOrTheSourceOfAnItem() = runTest {
        val server = server()
        val refused = server.call("create_item", """{"workspaceId":1,"draft":$CARD,"origin":"reader"}""")
        assertTrue(refused.isError())
        assertTrue(workspace.authored.isEmpty())
    }

    @Test
    fun anArgumentTheToolDoesNotKnowIsRefused() = runTest {
        val answer = server().call("list_items", """{"workspaceId":1,"extra":true}""")
        assertTrue(answer.isError())
    }

    @Test
    fun readOnlyModeHidesTheWritingToolsAndRefusesTheirCalls() = runTest {
        val server = server()
        readOnly = true
        val tools = server.ask("tools/list")["result"]!!.jsonObject["tools"] as JsonArray
        val names = tools.map { it.jsonObject["name"]!!.jsonPrimitive.content }
        assertFalse("create_item" in names)
        assertTrue("list_items" in names)
        val refused = server.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        assertTrue(refused.isError())
        readOnly = false
        assertTrue(workspace.authored.isEmpty())
        assertFalse(server.call("create_item", """{"workspaceId":1,"draft":$CARD}""").isError())
        assertEquals(1, workspace.authored.size)
    }

    @Test
    fun everyCallLeavesALineWithTheToolAndTheOutcomeButNotTheContent() = runTest {
        val server = server()
        server.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        readOnly = true
        server.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        assertEquals(listOf("create_item", "create_item"), log.map { it.tool })
        assertEquals(listOf(1, 1), log.map { it.workspaceId })
        assertEquals("ok", log[0].outcome)
        assertTrue(log[1].outcome.startsWith("refused"))
        assertTrue(log.none { "França" in it.outcome })
    }

    @Test
    fun theWindowIsToldOnlyWhenAWritingToolSucceeded() = runTest {
        val server = server()
        server.call("list_workspaces", "{}")
        assertEquals(0, writes)
        server.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        assertEquals(1, writes)
        server.call("create_item", """{"workspaceId":1,"draft":$CARD,"origin":"reader"}""")
        readOnly = true
        server.call("create_item", """{"workspaceId":1,"draft":$CARD}""")
        assertEquals(1, writes)
    }

    @Test
    fun aDryRunSaysWhatWouldChangeAndChangesNothing() = runTest {
        val server = server()
        val dry = server.call("create_item", """{"workspaceId":1,"draft":$CARD,"dryRun":true}""")
        assertFalse(dry.isError(), dry.text())
        assertTrue(Json.parseToJsonElement(dry.text()).jsonObject["dryRun"]!!.jsonPrimitive.boolean)
        assertTrue(workspace.authored.isEmpty())
        assertEquals(0, writes)
        assertEquals("ok (dry run)", log.last().outcome)
        val bad = server.call("create_item", """{"workspaceId":1,"draft":{"kind":"card"},"dryRun":true}""")
        assertTrue(bad.isError())
        assertTrue(server.call("create_item", """{"workspaceId":1,"draft":$CARD,"dryRun":"yes"}""").isError())
    }

    @Test
    fun everyWritingToolTakesDryRunAndAKeyAndCanPreview() = runTest {
        val writing = server().visibleTools().filter { it.writes }
        assertTrue(writing.isNotEmpty())
        writing.forEach { tool ->
            val properties = tool.schema["properties"]!!.jsonObject
            assertTrue("dryRun" in properties && "idempotencyKey" in properties, tool.name)
            assertTrue(tool.preview != null, tool.name)
        }
        val reading = server().visibleTools().filter { !it.writes }
        assertTrue(reading.none { "dryRun" in it.schema["properties"]!!.jsonObject })
    }

    @Test
    fun theSameKeyWithTheSameCallWritesOnceAndAnswersTheFirstAnswerAgain() = runTest {
        val server = server()
        val call = """{"workspaceId":1,"draft":$CARD,"idempotencyKey":"k1"}"""
        val first = server.call("create_item", call)
        val second = server.call("create_item", call)
        assertFalse(second.isError(), second.text())
        assertEquals(first.text(), second.text())
        assertEquals(1, workspace.authored.size)
        assertEquals(1, writes)
        assertTrue(second["_meta"]!!.jsonObject["replayed"]!!.jsonPrimitive.boolean)
        val other = server.call(
            "create_item",
            """{"workspaceId":1,"draft":$OTHER_CARD,"idempotencyKey":"k1"}""",
        )
        assertTrue(other.isError())
        assertEquals(1, workspace.authored.size)
    }

    @Test
    fun aKeyIsForgottenAfterTenMinutes() = runTest {
        val server = server()
        val call = """{"workspaceId":1,"draft":$CARD,"idempotencyKey":"k2"}"""
        server.call("create_item", call)
        clock += 11 * 60 * 1000L
        server.call("create_item", call)
        assertEquals(2, workspace.authored.size)
    }

    @Test
    fun aRefusedCallSaysWhichArgumentIsWrong() = runTest {
        val unknown = server().call("list_items", """{"workspaceId":1,"extra":true}""")
        assertTrue("extra" in unknown.text(), unknown.text())
        val missing = server().call("get_card", """{"workspaceId":1}""")
        assertTrue("itemId" in missing.text(), missing.text())
    }

    @Test
    fun serverInfoTellsTheVersionsAndWhatTheServerMayDo() = runTest {
        val server = server()
        val info = Json.parseToJsonElement(server.call("server_info", "{}").text()).jsonObject
        assertEquals("1.0.0", info["appVersion"]!!.jsonPrimitive.content)
        assertTrue(info["writeToolsEnabled"]!!.jsonPrimitive.boolean)
        assertTrue("create_item" in info["writeTools"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertTrue("planning" in info["schemas"]!!.jsonObject)
        readOnly = true
        val locked = Json.parseToJsonElement(server.call("server_info", "{}").text()).jsonObject
        assertFalse(locked["writeToolsEnabled"]!!.jsonPrimitive.boolean)
        assertTrue(locked["writeTools"]!!.jsonArray.isEmpty())
    }
}
