/*
 * Filename: McpPlanQueueToolsTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.planning.Planning
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L

/** The MCP client orders the queue of the plan, moves cards between boards and reads what was archived. */
@Suppress("TooManyFunctions") // one test per behaviour, and the calls they share
class McpPlanQueueToolsTest {
    private val planning = Planning()
    private val server = McpServer(McpToolbox(planning.core), "1.0.0", { false }, {}, { NOW })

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

    private suspend fun subject(title: String): String = call("create_plan_subject", """{"title":"$title"}""").of("uid")

    private suspend fun card(subjectUid: String, title: String, more: String = ""): JsonObject =
        call("create_plan_task", """{"title":"$title","subjectUid":"$subjectUid"$more}""")["task"]!!.jsonObject

    private suspend fun titles(): List<String> = call("study_plan", "{}").list("subjects").map { it.of("title") }

    private suspend fun current(): String = call("study_plan", "{}")["current"]!!.jsonObject.of("title")

    @Test
    fun theSubjectsListedTakeTheOrderGivenAndTheCurrentStays() = runTest {
        val (a, b, c) = listOf("A", "B", "C").map { subject(it) }

        val dry = call("reorder_plan_subjects", """{"subjectUids":["$c","$a"],"dryRun":true}""")
        assertEquals(listOf("C", "B", "A"), dry["wouldReturn"]!!.jsonObject.list("subjects").map { it.of("title") })
        assertEquals(listOf("A", "B", "C"), titles())

        call("reorder_plan_subjects", """{"subjectUids":["$c","$a"],"idempotencyKey":"o1"}""")
        call("reorder_plan_subjects", """{"subjectUids":["$c","$a"],"idempotencyKey":"o1"}""")

        assertEquals(listOf("C", "B", "A"), titles())
        assertEquals("A", current())
        assertTrue("uma só vez" in refused("reorder_plan_subjects", """{"subjectUids":["$b","$b"]}"""))
    }

    @Test
    fun theCurrentSubjectIsChosenAdvancedConcludedAndReturned() = runTest {
        val (a, b) = listOf("A", "B").map { subject(it) }

        call("set_current_plan_subject", """{"subjectUid":"$b"}""")
        assertEquals("B", current())

        val advanced = call("advance_plan_queue", "{}")
        assertEquals("A", current())
        assertEquals("0", advanced.list("subjects").single { it.of("uid") == b }.of("daysSinceSeen"))

        val done = call("complete_plan_subject", """{"subjectUid":"$a"}""")
        assertEquals(listOf("A"), done.list("concluded").map { it.of("title") })
        assertEquals("B", current())
        assertTrue("fila" in refused("set_current_plan_subject", """{"subjectUid":"$a"}"""))

        call("return_plan_subject", """{"subjectUid":"$a"}""")
        assertEquals(listOf("A", "B"), titles())
    }

    @Test
    fun aCardMovedToAnotherBoardKeepsItsUidAndTakesItsSubtasks() = runTest {
        val (from, to) = listOf("Origem", "Destino").map { subject(it) }
        call("set_plan_subject_prefix", """{"subjectUid":"$from","prefix":"ORI"}""")
        call("set_plan_subject_prefix", """{"subjectUid":"$to","prefix":"DES"}""")
        val parent = card(from, "Mãe", ""","state":"doing","tags":["x"]""")
        val child = card(from, "Filha", ""","parentUid":"${parent.of("uid")}"""")
        val move = """{"taskUid":"${parent.of("id")}","subjectUid":"$to""""

        val dry = call("move_plan_task", """$move,"dryRun":true}""")
        assertEquals("Destino", dry["wouldReturn"]!!.jsonObject["task"]!!.jsonObject.of("subject"))

        val moved = call("move_plan_task", "$move}")["task"]!!.jsonObject

        assertEquals(parent.of("uid"), moved.of("uid"))
        assertTrue(moved.of("id").startsWith("DES-"), moved.of("id"))
        assertEquals("doing", moved.of("state"))
        assertEquals("""["X"]""", moved["tags"].toString())
        val follower = call("get_plan_task", """{"taskUid":"${child.of("uid")}"}""")
        assertEquals("Destino", follower.of("subject"))
        assertEquals(parent.of("uid"), follower.of("parentUid"))
        assertEquals(parent.of("uid"), call("get_plan_task", """{"taskUid":"ORI-1"}""").of("uid"))
    }

    @Test
    fun aSubtaskMovedAloneStopsBeingOne() = runTest {
        val (from, to) = listOf("Origem", "Destino").map { subject(it) }
        val parent = card(from, "Mãe")
        val child = card(from, "Filha", ""","parentUid":"${parent.of("uid")}"""")

        val moved = call("move_plan_task", """{"taskUid":"${child.of("uid")}","subject":"Destino"}""")

        assertEquals(parent.of("uid"), moved.of("detachedFromParent"))
        assertEquals(JsonNull, moved["task"]!!.jsonObject["parentUid"])
        assertEquals(to, moved["task"]!!.jsonObject.of("subjectUid"))
        val why = refused("move_plan_task", """{"taskUid":"${parent.of("uid")}","subject":"Nenhum"}""")
        assertTrue("subject" in why, why)
    }

    @Test
    fun whatWasArchivedIsListedWithItsUidAndWhen() = runTest {
        val (kept, gone) = listOf("Fica", "Sai").map { subject(it) }
        val card = card(kept, "Arquivado")
        card(gone, "Junto")
        call("archive_plan_task", """{"taskUid":"${card.of("uid")}"}""")
        call("archive_plan_subject", """{"subjectUid":"$gone"}""")

        val subjects = call("list_plan_subjects", """{"includeArchived":true}""")
        val tasks = call("list_plan_tasks", """{"includeArchived":true}""")

        val archived = subjects.list("archived").single()
        assertEquals(gone, archived.of("uid"))
        assertEquals("1", archived.of("taskCount"))
        assertNotEquals("null", archived.of("archivedAt"))
        assertEquals(listOf("Arquivado", "Junto"), tasks.list("archived").map { it.of("title") }.sorted())
        assertTrue(tasks.list("archived").all { it.of("archivedAt") != "null" })
        assertEquals("0", tasks.of("total"))
        assertTrue("archived" !in call("list_plan_subjects", "{}"))
    }
}
