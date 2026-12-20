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

private const val CARD = """{"kind":"card","subtype":"qa","front":"Capital da França?","back":"Paris"}"""

class McpServerTest {
    private val log = mutableListOf<McpLogEntry>()
    private var readOnly = false
    private var writes = 0

    private val workspace = MemoryWorkspace()

    private suspend fun server(): McpServer {
        val core = openCore(workspace)
        return McpServer(McpToolbox(core), "1.0.0", { readOnly }, { log += it }, { NOW }) { writes++ }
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
                "notebook_errors", "study_plan", "create_item", "study_rate", "notebook_make_card",
                "create_plan_subject", "import_material_url", "import_material_text",
            ),
            names,
        )
        val forbidden = listOf("delete", "remove", "sync", "backup", "restore", "generate", "key", "setting", "pair")
        assertTrue(names.none { name -> forbidden.any { it in name } })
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
}
