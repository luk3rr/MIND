/*
 * Filename: McpPlanBatchToolsTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.planning.Planning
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

/** The MCP client changes many cards at once, renames tags and arranges the columns of a board. */
@Suppress("TooManyFunctions") // one test per behaviour, and the calls they share
class McpPlanBatchToolsTest {
    private val planning = Planning()
    private val server = McpServer(McpToolbox(planning.core), "1.0.0", { false }, {}, { NOW })

    private suspend fun answer(tool: String, arguments: String): Pair<Boolean, String> {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"$tool","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(server.handle(request)!!).jsonObject["result"]!!.jsonObject
        val text = result["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        return result["isError"]!!.jsonPrimitive.boolean to text
    }

    private suspend fun call(tool: String, arguments: String = "{}"): JsonObject {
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

    private suspend fun subject(): String = call("create_plan_subject", """{"title":"Português"}""").of("uid")

    private suspend fun card(subjectUid: String, title: String, more: String = ""): String =
        call("create_plan_task", """{"title":"$title","subjectUid":"$subjectUid"$more}""")
            .let { it["task"]!!.jsonObject.of("uid") }

    private suspend fun cards(): List<JsonObject> = call("list_plan_tasks").list("tasks")

    private suspend fun columns(): List<JsonObject> = call("list_plan_subjects").list("subjects").single().list("lanes")

    private suspend fun tags(): List<Pair<String, String>> =
        call("list_plan_tags").list("tags").map { it.of("tag") to it.of("count") }

    @Test
    fun theTagsAndMarkersOfManyCardsChangeAtOnceOrNotAtAll() = runTest {
        val subject = subject()
        val (a, b) = listOf("um", "dois").map { card(subject, it, ""","tags":["velha"]""") }
        val change = """"taskUids":["$a","$b"],"addTags":["#nova"],"removeTags":["VELHA"],"addMarkers":["Teoria"]"""

        val dry = call("update_plan_tasks", """{$change,"dryRun":true}""")
        assertEquals(true, dry["dryRun"]!!.jsonPrimitive.boolean)
        assertEquals(listOf("VELHA" to "2"), tags())

        call("update_plan_tasks", """{$change,"idempotencyKey":"k"}""")

        assertEquals(listOf("NOVA" to "2"), tags())
        assertTrue(cards().all { it["markers"].toString() == """["Teoria"]""" })
        val why = refused("update_plan_tasks", """{"taskUids":["$a","nada"],"tags":[]}""")
        assertTrue("nada" in why, why)
        assertEquals(listOf("NOVA" to "2"), tags())
        refused("update_plan_tasks", """{"filter":{},"tags":[]}""")
        refused("update_plan_tasks", """{"taskUids":["$a"]}""")
        refused("update_plan_tasks", """{"taskUids":["$a"],"tags":["${"x".repeat(60)}"]}""")
    }

    @Test
    fun aTagIsRenamedOnEveryCardAndJoinsTheOneAlreadyThere() = runTest {
        val subject = subject()
        card(subject, "um", ""","tags":["a","b"]""")
        card(subject, "dois", ""","tags":["a"]""")

        call("rename_plan_tag", """{"from":"a","to":"b"}""")

        assertEquals(listOf("B" to "2"), tags())
        assertTrue("from" in refused("rename_plan_tag", """{"from":"a","to":"c"}"""))
    }

    @Test
    fun theCardsAFilterKeepsAreArchivedWithTheirSubtasks() = runTest {
        val subject = subject()
        val parent = card(subject, "mãe", ""","tags":["sai"]""")
        card(subject, "filha", ""","parentUid":"$parent"""")
        card(subject, "fica")

        val done = call("archive_plan_tasks", """{"filter":{"tag":"sai"}}""")

        assertEquals(2, done["archivedTaskUids"]!!.jsonArray.size)
        assertEquals(listOf("fica"), cards().map { it.of("title") })
    }

    @Test
    fun columnsAreRenamedReorderedAndTakenAway() = runTest {
        val subject = subject()
        card(subject, "um")
        val (todo, doing, done) = columns().map { it.of("uid") }

        call("rename_plan_lane", """{"laneUid":"$doing","title":"Revisando"}""")
        call("reorder_plan_lanes", """{"laneUids":["$done","$todo"]}""")
        assertEquals(listOf("Feito", "Revisando", "A fazer"), columns().map { it.of("name") })

        refused("archive_plan_lane", """{"laneUid":"$todo"}""")
        call("archive_plan_lane", """{"laneUid":"$todo","destinationLaneUid":"$doing"}""")

        assertEquals(listOf("Feito", "Revisando"), columns().map { it.of("name") })
        assertEquals("Revisando", cards().single().of("lane"))
        refused("rename_plan_lane", """{"laneUid":"nada","title":"x"}""")
    }

    @Test
    fun theTagsOfTheBoardsAreInTheNaturalOrderOfTheirNames() = runTest {
        card(subject(), "um", ""","tags":["10","2","1"]""")
        assertEquals(listOf("1", "2", "10"), tags().map { it.first })
        assertEquals(listOf("1", "2", "10"), cards().single()["tags"]!!.jsonArray.map { it.jsonPrimitive.content })
    }
}
