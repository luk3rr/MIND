/*
 * Filename: McpMaterialItemToolsTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.mcp.McpServer
import com.luk3rr.mind.core.mcp.McpToolbox
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L

/** The MCP client looks after materials, topics and items of the workspaces. */
@Suppress("TooManyFunctions") // one test per behaviour, and the calls they share
class McpMaterialItemToolsTest {
    private val root = scratchFolder("mind-mcp-items")
    private val core = runBlocking { MindCore.open(root.absolutePath, { NOW }, { 0 }) }
    private val server = McpServer(McpToolbox(core, DiskImportFiles()), "1.0.0", { false }, {}, { NOW })
    private var first = ""
    private var second = ""

    @BeforeTest
    fun start(): Unit = runBlocking {
        core.dataFolder.start()
        first = call("create_workspace", """{"name":"Geral"}""").of("id")
        second = call("create_workspace", """{"name":"Português"}""").of("id")
    }

    @AfterTest
    fun remove() {
        (core as AutoCloseable).close()
        root.deleteRecursively()
    }

    private suspend fun answer(tool: String, arguments: String): Pair<Boolean, String> {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"$tool","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(server.handle(request)!!).jsonObject["result"]!!.jsonObject
        val text = result["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        return result["isError"]!!.jsonPrimitive.boolean to text
    }

    private suspend fun call(tool: String, arguments: String): JsonObject {
        val (failed, text) = answer(tool, arguments)
        assertTrue(!failed, text)
        return Json.parseToJsonElement(text).jsonObject
    }

    private suspend fun refused(tool: String, arguments: String): String {
        val (failed, text) = answer(tool, arguments)
        assertTrue(failed, text)
        return text
    }

    private fun JsonObject.of(name: String) = this[name]!!.jsonPrimitive.content

    private fun JsonObject.obj(name: String) = this[name]!!.jsonObject

    private fun JsonObject.list(name: String) = this[name]!!.jsonArray.map { it.jsonObject }

    private suspend fun material(workspace: String, name: String, text: String = "Texto de $name."): String {
        call("import_material_text", """{"workspaceId":$workspace,"name":"$name","text":"$text"}""")
        core.materials.awaitJobs()
        return materials(workspace).single { it.of("title") == name }.of("id")
    }

    private suspend fun materials(workspace: String, more: String = ""): List<JsonObject> =
        call("list_materials", """{"workspaceId":$workspace$more}""").list("materials")

    private suspend fun card(): String = call(
        "create_item",
        """{"workspaceId":$first,"draft":{"kind":"card","subtype":"qa","front":"Antes?","back":"Sim"}}""",
    ).of("itemId")

    private suspend fun items(): List<JsonObject> = call("list_items", """{"workspaceId":$first}""").list("items")

    @Test
    fun materialsAreRenamedPagedAndFilteredByTag(): Unit = runBlocking {
        val (a, _) = listOf("um", "dois").map { material(first, it) }
        call("add_material_tags", """{"workspaceId":$first,"materialIds":[$a],"tags":["lei"]}""")
        val rename = """"workspaceId":$first,"materialId":$a,"title":"Novo""""

        call("rename_material", """{$rename,"dryRun":true}""")
        assertTrue(materials(first).none { it.of("title") == "Novo" })
        call("rename_material", "{$rename}")

        assertEquals(listOf("Novo"), materials(first, ""","tags":["LEI"]""").map { it.of("title") })
        val page = call("list_materials", """{"workspaceId":$first,"limit":1,"offset":1}""")
        assertEquals("2", page.of("total"))
        assertEquals(1, page.list("materials").size)
        refused("rename_material", """{"workspaceId":$first,"materialId":99,"title":"x"}""")
    }

    @Test
    fun aMaterialMovesWithItsTitleAndTagsAndLeavesTheOldWorkspace(): Unit = runBlocking {
        val id = material(first, "apostila")
        call("add_material_tags", """{"workspaceId":$first,"materialIds":[$id],"tags":["banca"]}""")
        val move = """"workspaceId":$first,"materialId":$id,"toWorkspaceId":$second"""

        val dry = call("move_material", """{$move,"dryRun":true}""")
        assertEquals("0", dry.obj("leftBehind").of("linkedItems"))
        assertEquals(1, materials(first).size)
        assertTrue(materials(second).isEmpty())

        call("move_material", "{$move}")
        core.materials.awaitJobs()

        assertTrue(materials(first).isEmpty())
        val there = materials(second).single()
        assertEquals("apostila", there.of("title"))
        assertEquals("""["BANCA"]""", there["tags"].toString())
        assertEquals("indexed", there.of("status"))
    }

    @Test
    fun aMaterialTheOtherWorkspaceAlreadyHasStaysWhereItIs(): Unit = runBlocking {
        val id = material(first, "aqui", "mesmo texto")
        material(second, "la", "mesmo texto")

        val why = refused("move_material", """{"workspaceId":$first,"materialId":$id,"toWorkspaceId":$second}""")

        assertTrue("already has" in why, why)
        assertEquals(1, materials(first).size)
        refused("move_material", """{"workspaceId":$first,"materialId":$id,"toWorkspaceId":$first}""")
    }

    @Test
    fun topicsAreCreatedRenamedAndItemsMoveBetweenThem(): Unit = runBlocking {
        val item = card()
        val topic = call("create_topic", """{"workspaceId":$first,"name":"Sintaxe"}""").obj("topic").of("id")
        assertTrue("name" in refused("create_topic", """{"workspaceId":$first,"name":"sintaxe"}"""))
        call("rename_topic", """{"workspaceId":$first,"topicId":$topic,"name":"Regência"}""")

        call("set_items_topic", """{"workspaceId":$first,"itemIds":[$item],"topic":"Regência"}""")
        assertEquals("Regência", items().single().of("topic"))

        call("set_items_topic", """{"workspaceId":$first,"itemIds":[$item],"topic":null}""")
        assertEquals(JsonNull, items().single()["topic"])
        refused("set_items_topic", """{"workspaceId":$first,"itemIds":[99],"topic":"X"}""")
    }

    @Test
    fun anItemIsEditedInPartArchivedAndRestored(): Unit = runBlocking {
        val item = card()
        val ref = """"workspaceId":$first,"itemId":$item"""

        call("update_item", """{$ref,"front":"Depois?","dryRun":true}""")
        assertEquals("Antes?", items().single().of("front"))
        val edited = call("update_item", """{$ref,"front":"Depois?"}""").obj("item")
        assertEquals("Depois?", edited.of("front"))
        assertEquals("Sim", edited.of("back"))
        refused("update_item", "{$ref}")

        assertEquals("discarded", call("archive_item", "{$ref}").obj("item").of("status"))
        assertTrue("restore_item" in refused("update_item", """{$ref,"back":"Não"}"""))
        refused("archive_item", "{$ref}")
        val dry = call("restore_item", """{$ref,"dryRun":true}""")
        assertEquals(true, dry["dryRun"]!!.jsonPrimitive.boolean)
        assertEquals("approved", call("restore_item", "{$ref}").obj("item").of("status"))
    }
}
