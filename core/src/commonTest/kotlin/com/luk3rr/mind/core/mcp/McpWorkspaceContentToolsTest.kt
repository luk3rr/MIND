/*
 * Filename: McpWorkspaceContentToolsTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.openCore
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NOW = 1_700_000_000_000L

/** The rules of the tools over materials, files, items and topics, with all of those in memory. */
@Suppress("TooManyFunctions") // one test per behaviour, and the calls they share
class McpWorkspaceContentToolsTest {
    private val files = MemoryFiles()
    private val library = MemoryLibrary(files)
    private val items = MemoryItems()

    private suspend fun server(): McpServer {
        val core = FakeWorkspaceCore(openCore(MemoryWorkspace()), library, items)
        return McpServer(McpToolbox(core, files), "1.0.0", { false }, {}, { NOW })
    }

    private suspend fun McpServer.answer(tool: String, arguments: String): Pair<Boolean, String> {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"$tool","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(handle(request)!!).jsonObject["result"]!!.jsonObject
        val text = result["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        return result["isError"]!!.jsonPrimitive.boolean to text
    }

    private suspend fun McpServer.call(tool: String, arguments: String): JsonObject {
        val (failed, text) = answer(tool, arguments)
        assertTrue(!failed, text)
        return Json.parseToJsonElement(text).jsonObject
    }

    private suspend fun McpServer.refused(tool: String, arguments: String): String {
        val (failed, text) = answer(tool, arguments)
        assertTrue(failed, text)
        return text
    }

    private fun JsonObject.of(name: String) = this[name]!!.jsonPrimitive.content

    private fun titles(workspaceId: Int) = library.materials[workspaceId].orEmpty().map { it.title }

    @Test
    fun aPdfIsMarkedAsReadAndNothingElseIs() = runTest {
        val server = server()
        val pdf = library.add(1, "lei", "texto", kind = "pdf")
        val text = library.add(1, "nota", "texto")
        fun listed(result: JsonObject) = result["materials"]!!.jsonArray.map { it.jsonObject.of("read") }
        val ref = """"workspaceId":1,"materialId":$pdf"""

        server.call("mark_material_read", """{$ref,"read":true,"dryRun":true}""")
        assertEquals(listOf("false", "false"), listed(server.call("list_materials", """{"workspaceId":1}""")))
        server.call("mark_material_read", """{$ref,"read":true}""")
        assertEquals(listOf("true", "false"), listed(server.call("list_materials", """{"workspaceId":1}""")))
        server.call("mark_material_read", """{$ref,"read":false}""")
        assertEquals(listOf("false", "false"), listed(server.call("list_materials", """{"workspaceId":1}""")))
        server.refused("mark_material_read", """{"workspaceId":1,"materialId":$text,"read":true}""")
        server.refused("mark_material_read", """{"workspaceId":1,"materialId":99,"read":true}""")
    }

    @Test
    fun aMaterialIsListedRenamedAndMoved() = runTest {
        val server = server()
        val id = library.add(1, "lei", "texto")
        val ref = """"workspaceId":1,"materialId":$id"""

        server.call("rename_material", """{$ref,"title":"Lei","dryRun":true}""")
        server.call("rename_material", """{$ref,"title":"Lei"}""")
        assertEquals("1", server.call("list_materials", """{"workspaceId":1,"limit":5}""").of("total"))
        server.refused("rename_material", """{$ref,"title":" "}""")
        server.refused("rename_material", """{"workspaceId":1,"materialId":9,"title":"x"}""")

        val dry = server.call("move_material", """{$ref,"toWorkspaceId":2,"dryRun":true}""")
        assertEquals("1", dry["leftBehind"]!!.jsonObject.of("linkedItems"))
        assertEquals(listOf("Lei"), titles(1))
        server.call("move_material", """{$ref,"toWorkspaceId":2}""")

        assertEquals(emptyList(), titles(1))
        assertEquals(listOf("Lei"), titles(2))
    }

    @Test
    fun aMoveIsRefusedWhenItCannotBeSafe() = runTest {
        val server = server()
        val web = library.add(1, "pagina", "a", kind = "url")
        val reading = library.add(1, "lendo", "b", status = "queued")
        val twin = library.add(1, "igual", "c")
        library.add(2, "outro", "c")
        suspend fun why(id: Int, to: Int = 2) =
            server.refused("move_material", """{"workspaceId":1,"materialId":$id,"toWorkspaceId":$to}""")

        assertTrue("web page" in why(web))
        assertTrue("still being read" in why(reading))
        assertTrue("already has" in why(twin))
        assertTrue("another workspace" in why(twin, to = 1))
        files.contents.clear()
        assertTrue("not on this computer" in why(twin))
        assertEquals(3, titles(1).size)
    }

    @Test
    fun filesAreImportedOnceByContent() = runTest {
        val server = server()
        files.contents["/d/um.md"] = "um"
        files.contents["/d/copia.md"] = "um"
        val folder = """"workspaceId":1,"dir":"/d","tags":["x"]"""

        server.call("import_materials_dir", """{$folder,"dryRun":true}""")
        assertEquals(emptyList(), titles(1))
        server.call("import_materials_dir", "{$folder}")
        val again = server.call("import_material_file", """{"workspaceId":1,"path":"/d/um.md","title":"Outro"}""")

        assertEquals(1, titles(1).size)
        assertEquals("true", again.of("duplicate"))
        server.refused("import_material_file", """{"workspaceId":1,"path":"/nada"}""")
    }

    @Test
    fun itemsAreEditedArchivedAndGivenTopics() = runTest {
        val server = server()
        val ref = """"workspaceId":1,"itemId":1"""

        server.call("update_item", """{$ref,"front":"Depois?","dryRun":true}""")
        server.call("update_item", """{$ref,"front":"Depois?"}""")
        assertEquals("Depois?" to "Sim", items.item.front to items.item.back)
        server.refused("update_item", "{$ref}")
        server.refused("update_item", """{"workspaceId":1,"itemId":9,"front":"x"}""")

        server.call("archive_item", """{$ref,"dryRun":true}""")
        server.call("archive_item", "{$ref}")
        server.refused("archive_item", "{$ref}")
        server.refused("update_item", """{$ref,"front":"x"}""")
        server.call("restore_item", "{$ref}")
        server.refused("restore_item", "{$ref}")

        server.call("create_topic", """{"workspaceId":1,"name":"Crase","dryRun":true}""")
        server.call("create_topic", """{"workspaceId":1,"name":"Crase"}""")
        server.refused("create_topic", """{"workspaceId":1,"name":"crase","dryRun":true}""")
        server.call("rename_topic", """{"workspaceId":1,"topicId":1,"name":"Regência","dryRun":true}""")
        server.call("rename_topic", """{"workspaceId":1,"topicId":1,"name":"Regência"}""")
        server.call("set_items_topic", """{"workspaceId":1,"itemIds":[1],"topic":"Crase","dryRun":true}""")
        server.call("set_items_topic", """{"workspaceId":1,"itemIds":[1],"topic":"Crase"}""")
        assertEquals("Crase", items.item.topic)
    }
}
