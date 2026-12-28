/*
 * Filename: McpWorkspaceToolsTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.mcp.McpServer
import com.luk3rr.mind.core.mcp.McpToolbox
import com.luk3rr.mind.core.planning.TaskDraft
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L

/** The MCP client organizes the workspaces, the tags of their materials and the links of the plan. */
@Suppress("TooManyFunctions") // one test per behaviour, and the calls they share
class McpWorkspaceToolsTest {
    private val root = scratchFolder("mind-mcp-workspaces")
    private val core = runBlocking { MindCore.open(root.absolutePath, { NOW }, { 0 }) }
    private val server = McpServer(McpToolbox(core), "1.0.0", { false }, {}, { NOW })

    @AfterTest
    fun remove() {
        (core as AutoCloseable).close()
        root.deleteRecursively()
    }

    private fun <T> Result<T>.data(): T = (this as Result.Ok).data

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

    private suspend fun names(key: String = "workspaces"): List<String> =
        call("list_workspaces", """{"includeArchived":true}""")[key]!!.jsonArray.map { it.jsonObject.of("name") }

    private suspend fun workspace(name: String): Int {
        core.dataFolder.start()
        return call("create_workspace", """{"name":"$name"}""")["id"]!!.jsonPrimitive.int
    }

    private suspend fun material(workspaceId: Int, name: String): Int {
        core.openWorkspace(workspaceId).data()
        val file = MaterialFile(name, "A célula é a unidade básica da vida.".encodeToByteArray())
        core.materials.importFiles(workspaceId, listOf(file)).data()
        core.materials.awaitJobs()
        return core.library.list(WorkspaceOnlyInput(workspaceId)).data().materials.single { it.title in name }.id
    }

    private suspend fun tags(workspaceId: Int): List<List<String>> =
        core.library.list(WorkspaceOnlyInput(workspaceId)).data().materials.sortedBy { it.id }.map { it.tags }

    @Test
    fun workspacesAreCreatedRenamedArchivedAndRestored(): Unit = runBlocking {
        val id = workspace("Biologia")
        assertTrue("name" in refused("create_workspace", """{"name":"biologia"}"""))
        refused("create_workspace", """{"name":"   "}""")
        refused("create_workspace", """{"name":"Biologia","dryRun":true}""")
        assertEquals(
            "Química",
            call("create_workspace", """{"name":"Química","dryRun":true}""")["wouldReturn"]!!
                .jsonObject.of("name"),
        )
        assertEquals(listOf("Biologia"), names())
        call("create_workspace", """{"name":"Física","idempotencyKey":"k1"}""")
        call("create_workspace", """{"name":"Física","idempotencyKey":"k1"}""")
        assertEquals(listOf("Biologia", "Física"), names())

        val renamed = """{"workspaceId":$id,"name":"[G] Biologia [7,69%]"}"""
        call("rename_workspace", renamed.dropLast(1) + ""","dryRun":true}""")
        assertEquals("Biologia", names().first { "Biologia" in it })
        assertEquals("[G] Biologia [7,69%]", call("rename_workspace", renamed).of("name"))
        refused("rename_workspace", """{"workspaceId":$id,"name":"Física"}""")
        refused("rename_workspace", """{"workspaceId":99,"name":"Outro"}""")

        call("archive_workspace", """{"workspaceId":$id,"dryRun":true}""")
        assertEquals(emptyList(), names("archived"))
        assertTrue("archivedAt" in call("archive_workspace", """{"workspaceId":$id}"""))
        assertEquals(listOf("Física"), names())
        assertEquals(listOf("[G] Biologia [7,69%]"), names("archived"))
        assertTrue("archived" !in call("list_workspaces", "{}"))
        assertTrue("99" in refused("restore_workspace", """{"workspaceId":99}"""))
        refused("archive_workspace", """{"workspaceId":$id}""")
        refused("archive_workspace", """{"workspaceId":$id,"dryRun":true}""")
        // An archived workspace keeps its name taken.
        refused("create_workspace", """{"name":"[G] Biologia [7,69%]"}""")

        call("restore_workspace", """{"workspaceId":$id}""")
        assertEquals(listOf("[G] Biologia [7,69%]", "Física"), names())
        refused("restore_workspace", """{"workspaceId":$id}""")
    }

    @Test
    fun aNameThatArrivesAndIsAlreadyInUseHereIsShownNumbered(): Unit = runBlocking {
        workspace("Biologia")
        val second = workspace("Física")
        val catalog = (core as DefaultCoreApi).syncCatalog
        val local = catalog.list().single { it.id == second }
        // What a synchronization leaves behind: the other device gave it a name that another one has here.
        val store = BundledStoreFactory { NOW }.openWritableWorkspace(root.absolutePath, local.folder)
        store.write { saveMeta("workspace.name", "Biologia") }
        store.close()
        repeat(2) { catalog.exchanging(local) { } }
        assertEquals(listOf("Biologia", "Biologia (2)"), names())
    }

    @Test
    fun tagsAreWrittenInCapitalsOverOneOrAllMaterials(): Unit = runBlocking {
        val id = workspace("Biologia")
        val first = material(id, "Guia.md")
        val second = material(id, "Mapa.md")

        call("add_material_tags", """{"workspaceId":$id,"tags":["pre_edital"],"dryRun":true}""")
        assertEquals(listOf(emptyList<String>(), emptyList()), tags(id))
        val added = call("add_material_tags", """{"workspaceId":$id,"tags":["pre_edital"," Pre_Edital "]}""")
        assertEquals(2, added["materials"]!!.jsonArray.size)
        assertEquals(listOf(listOf("PRE_EDITAL"), listOf("PRE_EDITAL")), tags(id))

        call("set_material_tags", """{"workspaceId":$id,"materialId":$first,"tags":["b","a"]}""")
        assertEquals(listOf("A", "B"), tags(id).first())
        call("remove_material_tags", """{"workspaceId":$id,"materialIds":[$second],"tags":["pre_edital"]}""")
        assertEquals(emptyList(), tags(id).last())
        call("set_material_tags", """{"workspaceId":$id,"materialId":$first,"tags":[]}""")
        assertEquals(emptyList(), tags(id).first())

        assertTrue("99" in refused("add_material_tags", """{"workspaceId":$id,"materialIds":[99],"tags":["x"]}"""))
        refused("add_material_tags", """{"workspaceId":$id,"tags":["${"x".repeat(41)}"]}""")
        refused("add_material_tags", """{"workspaceId":$id,"tags":[]}""")
        val many = (1..31).joinToString(",") { "\"t$it\"" }
        refused("set_material_tags", """{"workspaceId":$id,"materialId":$first,"tags":[$many]}""")
        assertEquals(emptyList(), tags(id).first())
    }

    @Test
    fun aTagTypedOnTheScreenIsKeptInCapitalsToo(): Unit = runBlocking {
        val id = workspace("Biologia")
        val material = material(id, "Guia.md")
        core.tags.changeTags(MaterialTagsInput(id, listOf(material), listOf("pre"))).data()
        assertEquals(listOf("PRE"), tags(id).single())
        val subject = core.planning.createSubject("Citologia").data().queue.single()
        core.planning
            .createTask(TaskDraft(subject.uid, subject.lanes.first().uid, "Ler", tags = listOf("revisão")))
            .data()
        assertEquals(listOf("REVISÃO"), core.planning.load().data().queue.single().tasks.single().tags)
    }

    @Test
    fun aSubjectOfThePlanIsLinkedToAWorkspace(): Unit = runBlocking {
        val id = workspace("Biologia")
        val subject = core.planning.createSubject("Citologia").data().queue.single().uid
        val link = """{"subjectUid":"$subject","workspaceId":$id}"""

        val dry = call("set_plan_subject_workspace", link.dropLast(1) + ""","dryRun":true}""")
        assertEquals(id, dry["wouldReturn"]!!.jsonObject["workspaceId"]!!.jsonPrimitive.int)
        assertEquals(null, core.planning.load().data().queue.single().workspace)
        assertEquals(id, call("set_plan_subject_workspace", link)["workspaceId"]!!.jsonPrimitive.int)
        assertEquals(id, core.planning.load().data().queue.single().workspace?.id)
        val unlinked = call("set_plan_subject_workspace", """{"subjectUid":"$subject","workspaceId":null}""")
        assertEquals(JsonNull, unlinked["workspaceId"])
        assertEquals(null, core.planning.load().data().queue.single().workspace)

        refused("set_plan_subject_workspace", """{"subjectUid":"$subject","workspaceId":99}""")
        refused("set_plan_subject_workspace", """{"subjectUid":"nope","workspaceId":$id}""")
        refused("set_plan_subject_workspace", """{"subjectUid":"$subject"}""")
        call("archive_workspace", """{"workspaceId":$id}""")
        assertTrue("archived" in refused("set_plan_subject_workspace", link))
    }

    @Test
    fun aBackupOfAnArchivedWorkspaceComesBackInUseUnderItsNewName(): Unit = runBlocking {
        val id = workspace("Biologia")
        material(id, "Guia.md")
        call("rename_workspace", """{"workspaceId":$id,"name":"Genética"}""")
        call("archive_workspace", """{"workspaceId":$id}""")
        val backup = ByteArrayOutputStream()
        val sink = object : com.luk3rr.mind.core.backup.ByteSink {
            override suspend fun write(bytes: ByteArray, length: Int) = backup.write(bytes, 0, length)
        }
        core.backup.export(id, sink).data()
        call("rename_workspace", """{"workspaceId":$id,"name":"Antiga"}""")

        val input = ByteArrayInputStream(backup.toByteArray())
        val imported = core.backup.import(object : com.luk3rr.mind.core.backup.ByteSource {
            override suspend fun read(buffer: ByteArray) = input.read(buffer)

            override fun close() = Unit
        }).data()
        assertEquals(null, core.listWorkspaces().data().workspaces.single { it.id == imported.id }.archivedAt)
        core.openWorkspace(imported.id).data()
        assertEquals(listOf("Antiga"), names("archived"))
    }
}
