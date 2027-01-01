/*
 * Filename: McpHistoryToolsTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.planning.Planning
import com.luk3rr.mind.core.planning.TaskDraft
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class McpHistoryToolsTest {
    private val planning = Planning()
    private val server = McpServer(McpToolbox(planning.core), "1.0.0", { true }, nowMs = { planning.now })

    private suspend fun call(tool: String, arguments: String = "{}"): String {
        val answer = Json.parseToJsonElement(
            server.handle(
                """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"$tool","arguments":$arguments}}""",
            )!!,
        ).jsonObject["result"]!!.jsonObject
        return answer["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
    }

    private suspend fun json(tool: String, arguments: String = "{}") =
        Json.parseToJsonElement(call(tool, arguments)).jsonObject

    private fun JsonObject.list(name: String) = this[name]!!.jsonArray.map { it.jsonObject }

    private fun JsonObject.of(name: String) = (this[name] as JsonPrimitive).content

    private suspend fun cards(count: Int): List<String> {
        val subject = planning.queueOf("Português").queue[0]
        val drafts = (1..count).map { TaskDraft(subject.uid, subject.lanes[0].uid, "card $it ${"x".repeat(80)}") }
        return drafts.chunked(40).flatMap { planning.api.addTasks(it).data().uids }
    }

    private suspend fun finish(uid: String) {
        planning.now += 60_000
        planning.api.moveTask(uid, planning.api.load().data().queue[0].lanes[2].uid).data()
    }

    @Test
    fun aCardTellsItsHistoryInReadOnlyModeToo() = runTest {
        val card = cards(1).single()
        finish(card)

        val history = json("get_plan_task_history", """{"taskUid":"$card"}""")

        assertEquals(listOf("moved", "created"), history.list("events").map { it.of("kind") })
        assertEquals("60", history.of("leadTimeSeconds"))
        assertTrue(history["historyComplete"]!!.jsonPrimitive.boolean)
        assertEquals(listOf("A fazer", "Feito"), history.list("timeInLanes").map { it.of("lane") })
    }

    @Test
    fun anArchivedCardStillTellsItsHistory() = runTest {
        val card = cards(1).single()
        planning.api.archiveTask(card).data()

        val history = json("get_plan_task_history", """{"taskUid":"$card"}""")

        assertEquals("true", history.of("archived"))
    }

    @Test
    fun eventsAreFilteredByColumnKindOriginAndPeriod() = runTest {
        val card = cards(2).first()
        finish(card)

        assertEquals(1, json("list_plan_history", """{"lane":"feito"}""").list("events").size)
        assertEquals(2, json("list_plan_history", """{"kind":"created"}""").list("events").size)
        assertEquals(0, json("list_plan_history", """{"origin":"mcp"}""").list("events").size)
        assertEquals(0, json("list_plan_history", """{"to":"2000-01-01"}""").list("events").size)
        assertTrue("origin" in call("list_plan_history", """{"origin":"robot"}"""))
        assertTrue("from" in call("list_plan_history", """{"from":"yesterday"}"""))
    }

    @Test
    fun theFlowAddsUpTheColumnsAndCountsTheCompleted() = runTest {
        val first = cards(2).first()
        finish(first)

        val flow = json("list_plan_flow")

        assertEquals("1", flow.of("completed"))
        assertEquals("60", flow.of("averageLeadTimeSeconds"))
        assertEquals("120", flow.list("totals").first { it.of("lane") == "A fazer" }.of("seconds"))
        assertEquals(2, flow.list("cards").size)
        assertEquals(1, json("list_plan_flow", """{"state":"done"}""").list("cards").size)
    }

    @Test
    fun aLongAnswerIsCutAtWholeEntries() = runTest {
        cards(300)

        val text = call("list_plan_history", """{"limit":300}""")
        val first = Json.parseToJsonElement(text).jsonObject

        assertTrue(text.length <= 60_000)
        val next = first["nextOffset"]!!.jsonPrimitive.int
        assertEquals(first.list("events").size, next)
        assertEquals(300 - next, json("list_plan_history", """{"limit":300,"offset":$next}""").list("events").size)
    }
}
