/*
 * Filename: McpCollectionToolsTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.mcp.McpServer
import com.luk3rr.mind.core.mcp.McpToolbox
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val LIMIT = 60_000

/** The MCP client groups the workspaces in collections and reads the plan in answers that fit. */
@Suppress("TooManyFunctions") // one test per behaviour, and the calls they share
class McpCollectionToolsTest {
    private val root = scratchFolder("mind-mcp-collections")
    private val core = runBlocking { MindCore.open(root.absolutePath, { NOW }, { 0 }) }
    private var readOnly = false
    private val server = McpServer(McpToolbox(core), "1.0.0", { readOnly }, {}, { NOW })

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

    private fun JsonObject.list(name: String) = this[name]!!.jsonArray.map { it.jsonObject }

    private suspend fun workspace(name: String): Int {
        core.dataFolder.start()
        return call("create_workspace", """{"name":"$name"}""")["id"]!!.jsonPrimitive.int
    }

    private suspend fun collection(name: String): String = call("create_collection", """{"name":"$name"}""").of("uid")

    private suspend fun members(name: String): List<String> = call("list_collections", "{}").list("collections")
        .single { it.of("name") == name }.list("workspaces").map { it.of("name") }

    private fun database(sql: String): List<String> =
        readOnlyDriver(File(root, "collections.db").absolutePath).use { driver ->
            driver.rows(sql) { cursor -> with(Columns(cursor)) { text() ?: "-" } }
        }

    private val linkRows = "SELECT uid || ' ' || coalesce(deleted_at, '-') FROM collection_workspace ORDER BY uid"

    @Test
    fun collectionsAreCreatedRenamedAndListed(): Unit = runBlocking {
        workspace("Álgebra")
        assertEquals(emptyList(), call("list_collections", "{}").list("collections"))
        val dry = call("create_collection", """{"name":" Concurso ","dryRun":true}""")
        assertEquals("Concurso", dry["wouldReturn"]!!.jsonObject.of("name"))
        assertTrue(!File(root, "collections.db").exists())

        val uid = call("create_collection", """{"name":"Concurso","idempotencyKey":"k"}""").of("uid")
        assertEquals(uid, call("create_collection", """{"name":"Concurso","idempotencyKey":"k"}""").of("uid"))
        refused("create_collection", """{"name":"concurso"}""")
        refused("create_collection", """{"name":"CONCURSO","dryRun":true}""")
        refused("create_collection", """{"name":"  "}""")

        call("rename_collection", """{"collectionUid":"$uid","name":"Banco","dryRun":true}""")
        assertEquals(listOf("Concurso"), call("list_collections", "{}").list("collections").map { it.of("name") })
        assertEquals("Banco", call("rename_collection", """{"collection":"concurso","name":"Banco"}""").of("name"))
        assertEquals("BANCO", call("rename_collection", """{"collectionUid":"$uid","name":"BANCO"}""").of("name"))
        refused("rename_collection", """{"collection":"Nada","name":"Outro"}""")
        refused("rename_collection", """{"name":"Outro"}""")
        refused("rename_collection", """{"collection":"BANCO","collectionUid":"$uid","name":"Outro"}""")
    }

    @Test
    fun aWorkspaceIsPutInAndTakenOutReusingTheSameRow(): Unit = runBlocking {
        val algebra = workspace("Álgebra")
        val direito = workspace("Direito")
        val bank = collection("Banco")
        val other = collection("Outra")
        val pair = """{"collection":"banco","workspaceId":$algebra}"""

        assertTrue(
            call("add_workspace_to_collection", pair.dropLast(1) + ""","dryRun":true}""")
                ["wouldReturn"]!!.jsonObject.of("changed").toBoolean(),
        )
        assertEquals(emptyList(), database(linkRows))
        assertEquals("true", call("add_workspace_to_collection", pair).of("changed"))
        assertEquals("false", call("add_workspace_to_collection", pair).of("changed"))
        call("add_workspace_to_collection", """{"collectionUid":"$other","workspaceId":$algebra}""")
        val rows = database(linkRows)
        assertEquals(2, rows.size)

        val listed = call("list_workspaces", "{}").list("workspaces")
        assertEquals(
            listOf("Banco", "Outra"),
            listed.first { it.of("name") == "Álgebra" }.list("collections")
                .map { it.of("name") },
        )
        assertEquals(emptyList(), listed.first { it.of("id") == "$direito" }.list("collections"))
        val member = call("list_collections", "{}").list("collections").first().list("workspaces").single()
        assertEquals("$algebra", member.of("id"))
        assertTrue(rows.any { it.startsWith("$bank:${member.of("uid")} ") })

        call("remove_workspace_from_collection", pair.dropLast(1) + ""","dryRun":true}""")
        assertEquals(rows, database(linkRows))
        assertEquals("true", call("remove_workspace_from_collection", pair).of("changed"))
        assertEquals("false", call("remove_workspace_from_collection", pair).of("changed"))
        // Marked, never removed; the other collection is left alone.
        assertEquals(2, database(linkRows).size)
        assertEquals(1, database(linkRows).count { it.endsWith(" -") })
        assertEquals(listOf("Álgebra"), members("Outra"))
        assertEquals(emptyList(), members("Banco"))

        call("add_workspace_to_collection", pair)
        assertEquals(rows, database(linkRows))
        // A workspace that was never in any gets no identity by being taken out.
        assertEquals(
            "false",
            call("remove_workspace_from_collection", pair.replace("$algebra}", "$direito}"))
                .of("changed"),
        )
        refused("add_workspace_to_collection", """{"collection":"Banco","workspaceId":99}""")
        refused("add_workspace_to_collection", """{"collection":"Nada","workspaceId":$algebra}""")
        refused("remove_workspace_from_collection", """{"collectionUid":"nada","workspaceId":$algebra}""")
    }

    @Test
    fun archivedWorkspacesAreLeftOutUnlessAsked(): Unit = runBlocking {
        val algebra = workspace("Álgebra")
        collection("Banco")
        call("add_workspace_to_collection", """{"collection":"Banco","workspaceId":$algebra}""")
        call("archive_workspace", """{"workspaceId":$algebra}""")
        assertEquals(emptyList(), members("Banco"))
        val all = call("list_collections", """{"includeArchived":true}""").list("collections").single()
        assertTrue("archivedAt" in all.list("workspaces").single())
    }

    @Test
    fun aWorkspaceIsBornInACollectionThatExists(): Unit = runBlocking {
        core.dataFolder.start()
        val uid = collection("Banco")
        assertTrue("Nada" in refused("create_workspace", """{"name":"Redação","collection":"Nada"}"""))
        refused("create_workspace", """{"name":"Redação","collection":"Nada","dryRun":true}""")
        assertEquals(emptyList(), call("list_workspaces", "{}").list("workspaces"))
        val dry = call("create_workspace", """{"name":"Redação","collection":"banco","dryRun":true}""")
        assertEquals(uid, dry["wouldReturn"]!!.jsonObject.list("collections").single().of("uid"))
        assertEquals(emptyList(), members("Banco"))

        val byName = call("create_workspace", """{"name":"Redação","collection":"Banco"}""")
        assertEquals(uid, byName.list("collections").single().of("uid"))
        call("create_workspace", """{"name":"Inglês","collection":"$uid"}""")
        assertEquals(listOf("Redação", "Inglês"), members("Banco"))
    }

    @Test
    fun takingOutOfACollectionThatAbsorbedAnotherTakesEffect(): Unit = runBlocking {
        val algebra = workspace("Álgebra")
        val kept = collection("Banco")
        val joined = collection("Outra")
        call("add_workspace_to_collection", """{"collectionUid":"$joined","workspaceId":$algebra}""")
        // What a synchronization leaves when two devices made the same collection.
        writableDriver(File(root, "collections.db").absolutePath).use {
            it.run(
                "UPDATE collection SET deleted_at = '2026-03-09T00:00:00.000Z', merged_into = '$kept' " +
                    "WHERE uid = '$joined'",
            )
        }
        assertEquals(listOf("Álgebra"), members("Banco"))
        val pair = """{"collectionUid":"$kept","workspaceId":$algebra}"""
        assertEquals("true", call("remove_workspace_from_collection", pair).of("changed"))
        assertEquals(emptyList(), members("Banco"))
        assertEquals(0, database(linkRows).count { it.endsWith(" -") })
    }

    @Test
    fun readOnlyModeHidesAndRefusesEveryCollectionWrite(): Unit = runBlocking {
        val algebra = workspace("Álgebra")
        collection("Banco")
        readOnly = true
        val names = server.visibleTools().map { it.name }
        assertTrue("list_collections" in names)
        listOf(
            "create_collection" to """{"name":"X"}""",
            "rename_collection" to """{"collection":"Banco","name":"X"}""",
            "add_workspace_to_collection" to """{"collection":"Banco","workspaceId":$algebra}""",
            "remove_workspace_from_collection" to """{"collection":"Banco","workspaceId":$algebra}""",
        ).forEach { (tool, arguments) ->
            assertTrue(tool !in names)
            assertTrue("read-only" in refused(tool, arguments))
        }
        assertEquals(emptyList(), database(linkRows))
    }

    @Test
    fun aLongListOfTasksIsCutToWholeTasksAndPagesToTheEnd(): Unit = runBlocking {
        core.dataFolder.start()
        val subject = call("create_plan_subject", """{"title":"Estatística"}""").of("uid")
        val text = "a".repeat(2_000)
        val tasks = (1..50).joinToString(",") { """{"title":"T$it","description":"$text"}""" }
        assertTrue(!answer("create_plan_tasks", """{"subjectUid":"$subject","tasks":[$tasks]}""").first)

        val seen = mutableListOf<String>()
        var offset: Int? = 0
        var pages = 0
        while (offset != null) {
            val (failed, raw) = answer("list_plan_tasks", """{"offset":$offset}""")
            assertTrue(!failed && raw.length <= LIMIT, "${raw.length}")
            val page = Json.parseToJsonElement(raw).jsonObject
            assertEquals("50", page.of("total"))
            seen += page.list("tasks").map { it.of("title") }
            offset = page["nextOffset"]?.jsonPrimitive?.int
            pages++
        }
        assertEquals((1..50).map { "T$it" }, seen)
        assertTrue(pages > 1)

        val summary = call("list_plan_tasks", """{"summary":true}""")
        assertEquals(50, summary.list("tasks").size)
        assertTrue(summary.list("tasks").none { "description" in it })
        assertTrue("truncated" !in summary)
        // What fits is answered as before.
        val small = call("list_plan_tasks", """{"limit":2}""")
        assertTrue("truncated" !in small && "nextOffset" !in small)
        assertEquals(text, small.list("tasks").first().of("description"))

        // One task too large on its own goes without its text instead of stalling the pages.
        val huge = "b".repeat(70_000)
        val first = small.list("tasks").first().of("uid")
        assertTrue(!answer("update_plan_task", """{"taskUid":"$first","description":"$huge"}""").first)
        val cut = call("list_plan_tasks", "{}")
        assertEquals("true", cut.list("tasks").single().of("descriptionOmitted"))
        assertEquals("1", cut.of("nextOffset"))
    }

    @Test
    fun aTaskIsFoundByTheIdOnItsCard(): Unit = runBlocking {
        core.dataFolder.start()
        val stats = call("create_plan_subject", """{"title":"Estatística"}""").of("uid")
        val law = call("create_plan_subject", """{"title":"Direito"}""").of("uid")
        call("set_plan_subject_prefix", """{"subjectUid":"$stats","prefix":"ESTAT"}""")
        call("create_plan_task", """{"subjectUid":"$stats","title":"Média"}""")
        call("create_plan_task", """{"subjectUid":"$law","title":"Sem número"}""")

        assertEquals("Média", call("get_plan_task", """{"id":"estat-1"}""").of("title"))
        assertEquals("Média", call("get_plan_task", """{"id":"1","subject":"estatística"}""").of("title"))
        assertEquals("Média", call("get_plan_task", """{"taskUid":"ESTAT-1"}""").of("title"))
        assertEquals("Média", call("get_plan_task", """{"id":"ESTAT-1","subjectUid":"$stats"}""").of("title"))
        assertTrue("subject" in refused("get_plan_task", """{"id":"1"}"""))
        assertTrue("subject" in refused("get_plan_task", """{"id":"ESTAT-1","subject":"Direito"}"""))
        refused("get_plan_task", """{"id":"1","subject":"Direito"}""")
        refused("get_plan_task", """{"id":"ESTAT-9"}""")
        refused("get_plan_task", """{"id":"ESTAT-1","taskUid":"ESTAT-1"}""")
        refused("get_plan_task", "{}")
    }
}
