/*
 * Filename: McpMentionTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.mcp.McpServer
import com.luk3rr.mind.core.mcp.McpToolbox
import com.luk3rr.mind.core.mentions.MentionSyntax
import com.luk3rr.mind.core.planning.TaskDraft
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L

/** The MCP client links a material to a card by its identifier, and reads the card with the current name. */
class McpMentionTest {
    private val root = scratchFolder("mind-mcp-links")
    private val core = runBlocking { MindCore.open(root.absolutePath, { NOW }, { 0 }) }
    private val server = McpServer(McpToolbox(core), "1.0.0", { false }, {}, { NOW })

    @AfterTest
    fun remove() {
        (core as AutoCloseable).close()
        root.deleteRecursively()
    }

    private fun <T> Result<T>.data(): T = (this as Result.Ok).data

    private suspend fun call(tool: String, arguments: String): JsonObject {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"$tool","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(server.handle(request)!!).jsonObject["result"]!!.jsonObject
        val text = result["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        assertFalse(result["isError"]!!.jsonPrimitive.boolean, text)
        return Json.parseToJsonElement(text).jsonObject
    }

    private fun JsonObject.of(name: String) = this[name]!!.jsonPrimitive.content

    private suspend fun refused(tool: String, arguments: String): String {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"$tool","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(server.handle(request)!!).jsonObject["result"]!!.jsonObject
        assertTrue(result["isError"]!!.jsonPrimitive.boolean)
        return result["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
    }

    @Test
    fun aPageOfAPdfIsFoundLinkedAndRead() = runBlocking {
        core.dataFolder.start()
        core.workspaces.create(WorkspaceCreateInput("Biologia")).data()
        val workspace = core.listWorkspaces().data().workspaces.single().id
        core.openWorkspace(workspace).data()
        val original = File(root, "Atlas.pdf").also { writeSyntheticPdf(it, pages = 3) }
        core.materials.importFiles(workspace, listOf(MaterialFile(original.name, original.readBytes()))).data()
        core.materials.awaitJobs()
        val subject = core.planning.createSubject("Citologia").data().queue.single()
        core.planning.createTask(TaskDraft(subject.uid, subject.lanes.first().uid, "Ler")).data()
        val task = core.planning.load().data().queue.single().tasks.single().uid

        val found = call("search_link_targets", """{"query":"atlas","page":2}""")["targets"]!!
            .jsonArray.single().jsonObject
        assertEquals("3", found.of("pages"))
        assertEquals("2", found.of("page"))
        val ref = found.of("ref")
        val one = """{"taskUid":"$task","links":["$ref"]"""
        assertTrue("3 pages" in refused("add_plan_task_links", """$one,"page":4}"""))
        assertTrue("starts at 1" in refused("add_plan_task_links", """$one,"page":0}"""))
        assertTrue(
            "one link" in refused("add_plan_task_links", """{"taskUid":"$task","links":["$ref","$ref"],"page":1}"""),
        )

        call("add_plan_task_links", """$one,"page":2}""")
        // The same page again writes nothing; without a page it is another link.
        val linked = core.planning.load().data().queue.single().tasks.single().description
        val material = MentionSyntax.find(linked).single().mention
        call("add_plan_task_links", """{"taskUid":"$task","links":["${MentionSyntax.uri(material.ref)}"],"page":2}""")
        val read = call("get_plan_task", """{"taskUid":"$task"}""")
        assertEquals("2", read["links"]!!.jsonArray.single().jsonObject.of("page"))
        assertTrue(read.of("description").endsWith("[](mind://page/2)"))
    }

    @Test
    fun aMaterialIsLinkedByItsIdentifierAndReadByItsCurrentName() = runBlocking {
        core.dataFolder.start()
        core.workspaces.create(WorkspaceCreateInput("Biologia")).data()
        val workspace = core.listWorkspaces().data().workspaces.single().id
        core.openWorkspace(workspace).data()
        val file = MaterialFile("Guia.md", "A célula é a unidade básica da vida.".encodeToByteArray())
        core.materials.importFiles(workspace, listOf(file)).data()
        val material = core.library.list(WorkspaceOnlyInput(workspace)).data().materials.single()
        val subject = core.planning.createSubject("Citologia").data().queue.single()
        core.planning.createTask(TaskDraft(subject.uid, subject.lanes.first().uid, "Ler")).data()
        val task = core.planning.load().data().queue.single().tasks.single().uid

        val found = call("search_link_targets", """{"query":"gui","type":"material"}""")["targets"]!!
            .jsonArray.single().jsonObject
        assertEquals("material:$workspace:${material.id}", found.of("ref"))
        val arguments = """{"taskUid":"$task","links":["${found.of("ref")}"]}"""
        call("add_plan_task_links", """{"taskUid":"$task","links":["${found.of("ref")}"],"dryRun":true}""")
        assertEquals("", core.planning.load().data().queue.single().tasks.single().description)
        call("add_plan_task_links", arguments)
        call("add_plan_task_links", arguments.replace(found.of("ref"), "material:$workspace:${material.id}"))

        core.library.rename(MaterialRenameInput(workspace, material.id, "Guia novo")).data()
        val read = call("get_plan_task", """{"taskUid":"$task"}""")
        val link = read["links"]!!.jsonArray.single().jsonObject
        assertEquals("Guia novo", link.of("name"))
        assertEquals("found", link.of("status"))
        assertTrue(read.of("description").startsWith("[@Guia novo](mind://material/"))
    }
}
