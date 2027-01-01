/*
 * Filename: McpReadingToolsTest.kt
 * Created on: January 1, 2027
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
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 2026-03-10 at 15:00 UTC. */
private const val NOW = 1_773_154_800_000L

/** What an MCP client reads of the progress of the reading, over real databases with made-up rows. */
@Suppress("TooManyFunctions") // one test per behaviour, and the calls they share
class McpReadingToolsTest {
    private val root = scratchFolder("mind-mcp-reading")
    private val core = runBlocking { MindCore.open(root.absolutePath, { NOW }, { 0 }) }
    private val server = McpServer(McpToolbox(core, DiskImportFiles()), "1.0.0", { false }, {}, { NOW })

    @BeforeTest
    fun start(): Unit = runBlocking {
        core.dataFolder.start()
        call("create_workspace", """{"name":"Statistics"}""")
        sql(
            material(1, "Alpha", 100, "indexed"),
            material(2, "Beta", null, "queued"),
            "INSERT INTO page_progress (uid, material_id, day, ranges) VALUES " +
                "('a:2026-03-08:pc', 1, '2026-03-08', '1-10'), ('a:2026-03-10:pc', 1, '2026-03-10', '11-14'), " +
                "('a:2026-03-10:tab', 1, '2026-03-10', '13-16')",
            session("2026-03-07", 300),
            session("2026-03-08", 1200),
            session("2026-03-10", 600),
            "INSERT INTO meta (key, value) SELECT 'reader.read.' || uid, '1' FROM material WHERE id = 1",
        )
    }

    @AfterTest
    fun remove() {
        (core as AutoCloseable).close()
        root.deleteRecursively()
    }

    private fun material(id: Int, title: String, pages: Int?, status: String) =
        "INSERT INTO material (id, title, kind, filename, stored_path, status, page_count, created_at) VALUES " +
            "($id, '$title', 'pdf', 'a.pdf', 'files/$id/a.pdf', '$status', ${pages ?: "NULL"}, " +
            "'2026-03-01T10:00:00.000Z')"

    private fun session(day: String, seconds: Int) =
        "INSERT INTO study_session (started_at, ended_at, seconds, source, day, material_id) VALUES " +
            "('${day}T10:00:00.000Z', '${day}T11:00:00.000Z', $seconds, 'reading', '$day', 1)"

    private fun sql(vararg statements: String) {
        val database = File(root, "workspaces").walk().first { it.name == "workspace.db" }
        writableDriver(database.path).use { driver ->
            driver.execute(null, "UPDATE writer SET now_ms = $NOW", 0)
            statements.forEach { driver.execute(null, it, 0) }
        }
    }

    private suspend fun call(tool: String, arguments: String): JsonObject {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"$tool","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(server.handle(request)!!).jsonObject["result"]!!.jsonObject
        val text = result["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(!result["isError"]!!.jsonPrimitive.boolean, text)
        return Json.parseToJsonElement(text).jsonObject
    }

    private fun JsonObject.of(key: String) =
        get(key).let { if (it is JsonNull) "null" else checkNotNull(it) { "no $key in $this" }.jsonPrimitive.content }

    private fun JsonObject.rows(key: String = "rows") = get(key)!!.jsonArray.map { it.jsonObject }

    private fun JsonObject.days() = rows().map { "${it.of("day")} ${it.of("pages")} ${it.of("seconds")}" }

    @Test
    fun theSeriesHasADayPerDocumentWithPagesOfEveryDeviceAndUnknownPagesBeforeTheRecord() = runBlocking {
        val log = call("reading_log", "{}")

        assertEquals("2026-03-08", log.of("pagesTrackedSince"))
        assertEquals(listOf("2026-03-07 null 300", "2026-03-08 10 1200", "2026-03-10 6 600"), log.days())
        assertEquals("16", log.of("totalPages"))
        assertEquals("16", log.rows().last().of("lastPage"))
    }

    @Test
    fun theLastDaysAndTheDatesNarrowTheSeriesAndItPages() = runBlocking {
        assertEquals(listOf("2026-03-10 6 600"), call("reading_log", """{"days":2}""").days())
        assertEquals(
            listOf("2026-03-08 10 1200"),
            call("reading_log", """{"from":"2026-03-08","to":"2026-03-09"}""").days(),
        )
        val first = call("reading_log", """{"limit":1}""")
        assertEquals("true" to "1", first.of("truncated") to first.of("nextOffset"))
        assertEquals(emptyList(), call("reading_log", """{"workspaceId":1,"materialId":2}""").days())
    }

    @Test
    fun aCardOfThePlanNarrowsTheSeriesToWhatItCites() = runBlocking {
        call("create_plan_subject", """{"title":"Statistics"}""")
        val task = call("create_plan_task", """{"title":"Chapter 1","subject":"Statistics"}""")
            .getValue("task").jsonObject.of("uid")
        call("add_plan_task_links", """{"taskUid":"$task","links":["material:1:2"]}""")

        assertEquals(emptyList(), call("reading_log", """{"taskUid":"$task"}""").days())

        call("add_plan_task_links", """{"taskUid":"$task","links":["material:1:1"]}""")
        assertEquals(3, call("reading_log", """{"taskUid":"$task"}""").days().size)
    }

    @Test
    fun theReviewsShowWhatIsOverdueAndHowOftenEachTopicWasRight() = runBlocking {
        val card = call(
            "create_item",
            """{"workspaceId":1,"topic":"Inference","draft":{"kind":"card","subtype":"qa","front":"Q","back":"A"}}""",
        ).of("itemId")
        val question = call(
            "create_item",
            """{"workspaceId":1,"draft":{"kind":"question","subtype":"multiple_choice","statement":"S",""" +
                """"options":[{"key":"A","text":"x","why":"y"},{"key":"B","text":"z","why":"w"}],""" +
                """"answer":"A","explanation":"e"}}""",
        ).of("itemId")
        call("study_rate", """{"workspaceId":1,"itemId":$card,"rating":1}""")
        sql(
            "UPDATE card_state SET due = '2026-03-07T12:00:00.000Z'",
            "INSERT INTO attempt (item_id, answer, correct, answered_at, day) VALUES " +
                "($question, 'A', 1, '2026-03-02T10:00:00.000Z', '2026-03-02'), " +
                "($question, 'B', 0, '2026-03-10T10:00:00.000Z', '2026-03-10')",
        )

        val due = call("due_reviews", "{}")
        assertEquals("1" to "0", due.of("overdue") to due.of("dueToday"))
        assertEquals("3", due.rows("workspaces").single().of("oldestOverdueDays"))

        val accuracy = call("study_accuracy", "{}")
        assertEquals(listOf("null", "Inference"), accuracy.rows("topics").map { it.of("topic") })
        assertEquals(
            listOf("2026-03-02", "2026-03-09", "2026-03-09"),
            accuracy.rows("periods").map { it.of("start") },
        )
        assertEquals("0.5", accuracy.getValue("questions").jsonObject.of("accuracy"))
        assertEquals("0.0", accuracy.getValue("cards").jsonObject.of("accuracy"))
    }

    @Test
    fun theMaterialsCarryTheDateOfTheMarkAndCanBeFilteredByStatusAndRead() = runBlocking {
        val all = call("list_materials", """{"workspaceId":1}""").rows("materials")
        assertTrue(all.first { it.of("title") == "Alpha" }.of("readAt").startsWith("2026-03-10T15:00"))
        assertEquals("null", all.first { it.of("title") == "Beta" }.of("readAt"))

        val queued = call("list_materials", """{"workspaceId":1,"status":"queued"}""").rows("materials")
        assertEquals(listOf("Beta"), queued.map { it.of("title") })
        val read = call("list_materials", """{"workspaceId":1,"read":true}""").rows("materials")
        assertEquals(listOf("Alpha"), read.map { it.of("title") })
    }
}
