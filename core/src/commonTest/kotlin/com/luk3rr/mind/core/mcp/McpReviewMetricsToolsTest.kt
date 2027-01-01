/*
 * Filename: McpReviewMetricsToolsTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.MetricsApi
import com.luk3rr.mind.core.NoMetrics
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.metrics.ReviewFacts
import com.luk3rr.mind.core.metrics.WorkspaceReviews
import com.luk3rr.mind.core.metrics.dateOf
import com.luk3rr.mind.core.metrics.dayNumber
import com.luk3rr.mind.core.planning.Planning
import com.luk3rr.mind.core.store.DayAnswers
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
import kotlin.test.assertTrue

private const val TODAY = "2026-03-10"

private val FACTS = ReviewFacts(
    dayStart = "2026-03-10T07:00:00.000Z",
    dayEnd = "2026-03-11T07:00:00.000Z",
    workspaces = listOf(
        WorkspaceReviews(
            1,
            "Statistics",
            false,
            listOf("2026-03-09T07:00:00.000Z", "2026-03-10T12:00:00.000Z"),
            listOf(
                DayAnswers("2026-02-27", "Inference", false, 4, 3),
                DayAnswers(TODAY, "Inference", false, 1, 1),
                DayAnswers(TODAY, null, true, 2, 1),
            ),
        ),
        WorkspaceReviews(2, "Old", true, emptyList(), emptyList()),
    ),
    unavailable = listOf("Workspace Broken: no file"),
)

/** Waiting reviews and accuracy as an MCP client asks for them, over made-up facts. */
class McpReviewMetricsToolsTest {
    private val planning = Planning()
    private val core = object : CoreApi by planning.core {
        override val metrics = object : MetricsApi by NoMetrics {
            override suspend fun reviews(firstDay: String): Result<ReviewFacts> = Result.Ok(FACTS)
        }

        override fun studyDay(daysAgo: Int): String = dateOf(dayNumber(TODAY) - daysAgo)
    }
    private val server = McpServer(McpToolbox(core), "1.0.0", { false }, {}, { 0 })

    private suspend fun answer(tool: String, arguments: String): Pair<Boolean, String> {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"$tool","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(server.handle(request)!!).jsonObject.getValue("result").jsonObject
        val text = result.getValue("content").jsonArray.single().jsonObject.getValue("text").jsonPrimitive.content
        return result.getValue("isError").jsonPrimitive.boolean to text
    }

    private suspend fun ok(tool: String, arguments: String = "{}"): JsonObject {
        val (failed, text) = answer(tool, arguments)
        assertTrue(!failed, text)
        return Json.parseToJsonElement(text).jsonObject
    }

    private fun JsonObject.of(key: String) =
        getValue(key).let { if (it is JsonNull) "null" else it.jsonPrimitive.content }

    private fun JsonObject.child(key: String) = getValue(key).jsonObject

    private fun JsonObject.list(key: String) = getValue(key).jsonArray.map { it.jsonObject }

    @Test
    fun whatIsWaitingIsSplitBetweenOverdueAndToday() = runTest {
        val due = ok("due_reviews")

        assertEquals("1" to "1", due.of("overdue") to due.of("dueToday"))
        assertEquals("1", due.list("workspaces").single().of("oldestOverdueDays"))
        assertEquals(2, ok("due_reviews", """{"includeArchived":true}""").list("workspaces").size)
        val old = ok("due_reviews", """{"workspaceId":2}""").list("workspaces").single()
        assertEquals("null" to "0", old.of("oldestDue") to old.of("oldestOverdueDays"))
        assertTrue(answer("due_reviews", """{"workspaceId":9}""").first)
    }

    @Test
    fun theAccuracyComesByTopicAndByPeriod() = runTest {
        val all = ok("study_accuracy")

        assertEquals("0.8", all.child("cards").of("accuracy"))
        assertEquals("0.5", all.child("questions").of("accuracy"))
        assertEquals(listOf("null", "Inference"), all.list("topics").map { it.of("topic") })
        assertEquals(listOf("2026-02-23", "2026-03-09", "2026-03-09"), all.list("periods").map { it.of("start") })
        val month = ok("study_accuracy", """{"groupBy":"month","days":1}""")
        assertEquals(listOf("2026-03-01", "2026-03-01"), month.list("periods").map { it.of("start") })
        assertEquals("null", month.list("periods").first().child("cards").of("accuracy"))
        assertEquals(2, ok("study_accuracy", """{"groupBy":"day","to":"2026-03-01"}""").list("periods").size + 1)
        assertTrue(answer("study_accuracy", """{"groupBy":"year"}""").first)
    }
}
