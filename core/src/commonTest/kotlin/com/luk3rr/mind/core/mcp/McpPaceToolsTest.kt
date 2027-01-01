/*
 * Filename: McpPaceToolsTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.MetricsApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.mentions.MentionIndex
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionTarget
import com.luk3rr.mind.core.mentions.MentionsApi
import com.luk3rr.mind.core.mentions.NoMentions
import com.luk3rr.mind.core.metrics.DayPages
import com.luk3rr.mind.core.metrics.DocKey
import com.luk3rr.mind.core.metrics.Document
import com.luk3rr.mind.core.metrics.ReadingFacts
import com.luk3rr.mind.core.metrics.TimeSlice
import com.luk3rr.mind.core.metrics.WorkspaceFacts
import com.luk3rr.mind.core.metrics.dateOf
import com.luk3rr.mind.core.metrics.dayNumber
import com.luk3rr.mind.core.planning.Planning
import com.luk3rr.mind.core.reading.PageRanges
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
private val CHAPTER = DocKey.Material(1, 1)
private val UNKNOWN = DocKey.Material(1, 2)
private val TEXTBOOK = DocKey.Book("textbook")

private fun document(key: DocKey, title: String, pages: Int?, lastPage: Int? = null) =
    Document(key, title, "pdf", "indexed", pages, lastPage, false, null)

private val FACTS = ReadingFacts(
    workspaces = listOf(WorkspaceFacts(1, "Statistics", false, 45)),
    documents = listOf(
        document(CHAPTER, "Chapter", 100, 41),
        document(UNKNOWN, "Queued", null),
        document(TEXTBOOK, "Textbook", 300),
    ).associateBy { it.key },
    pages = listOf(DayPages("2026-03-09", CHAPTER, PageRanges.parse("1-40"))),
    time = listOf(
        TimeSlice("2026-03-09", "reading", 1, CHAPTER, 7200),
        TimeSlice(TODAY, "cards", 1, null, 1800),
        TimeSlice(TODAY, "practice", 1, null, 900),
        TimeSlice("2026-03-08", "reading", null, TEXTBOOK, 3600),
    ),
    trackingSince = "2026-03-09",
    unavailable = emptyList(),
)

/** Pace, cards and study time as an MCP client asks for them, over made-up facts and a real plan. */
class McpPaceToolsTest {
    private val planning = Planning()
    private var workspaceUid = ""
    private val core = object : CoreApi by planning.core {
        override val metrics = object : MetricsApi {
            override suspend fun facts(): Result<ReadingFacts> = Result.Ok(FACTS)

            override suspend fun readDates(workspaceId: Int): Result<Map<Int, String>> = Result.Ok(emptyMap())
        }
        override val mentions: MentionsApi = object : MentionsApi by NoMentions {
            override suspend fun index(): Result<MentionIndex> = Result.Ok(
                MentionIndex(
                    listOf(
                        MentionTarget(MentionKind.MATERIAL, "c", "Chapter", "S", "w", 1, 1),
                        MentionTarget(MentionKind.MATERIAL, "q", "Queued", "S", "w", 1, 2),
                        MentionTarget(MentionKind.BOOK, "textbook", "Textbook", "Acervo"),
                    ),
                ),
            )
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

    /** A subject with a theory card on the chapter and the queued file, another on the textbook, and a done one. */
    private suspend fun plan() {
        planning.queueOf("Statistics")
        fun link(doc: String) = "[@d](mind://$doc)"
        suspend fun card(title: String, state: String, vararg docs: String) = ok(
            "create_plan_task",
            """{"title":"$title","subject":"Statistics","state":"$state","markers":["Teoria"],""" +
                """"description":"${docs.joinToString(" ") { link(it) }}"}""",
        )
        card("One", "todo", "material/w/c", "material/w/q")
        card("Two", "doing", "book/textbook")
        card("Three", "done", "material/w/c")
        planning.api.load().data()
    }

    @Test
    fun thePaceGivesTheWindowsWhatIsLeftAndWhatItTakes() = runTest {
        plan()

        val pace = ok("reading_pace", """{"targetDate":"2026-04-09"}""")

        val week = pace.list("windows").first()
        assertEquals("20.0", week.of("pagesPerHour"))
        assertEquals("2", week.of("measuredDays"))
        assertEquals("360", pace.child("theory").of("remainingPages"))
        assertEquals("1", pace.child("theory").of("documentsWithUnknownPages"))
        assertEquals("12.0", pace.child("theory").child("projection").of("requiredPagesPerDay"))
        assertEquals("3", pace.of("cards"))
        assertEquals("1", pace.of("cardsDone"))
        assertEquals(1, pace.list("workspaces").size)
        assertEquals(
            "60",
            ok("reading_pace", """{"materialId":1,"workspaceId":1}""").child("selection").of("remainingPages"),
        )
        assertTrue(answer("reading_pace", """{"targetDate":"2026-03-10"}""").first)
        assertTrue(answer("reading_pace", """{"marker":"Nope"}""").first)
    }

    @Test
    fun theCardsShowTheirDocumentsWholeAndLeaveTheDoneOnesOut() = runTest {
        plan()

        val open = ok("card_progress", """{"targetDate":"2026-03-20"}""").list("cards")

        assertEquals(listOf("One", "Two"), open.map { it.of("title") })
        assertEquals("60", open.first().of("remainingPages"))
        assertEquals("6.0", open.first().of("requiredPagesPerDay"))
        assertEquals("7200", open.first().of("totalSeconds"))
        assertEquals("40", open.first().of("pagesLast14Days"))
        assertEquals("300", open.last().of("remainingPages"))
        val all = ok("card_progress", """{"includeDone":true}""").list("cards")
        assertEquals("0", all.single { it.of("title") == "Three" }.of("remainingPages"))
        val named = ok("card_progress", """{"taskUid":"${all.last().of("uid")}"}""").list("cards")
        assertEquals(1, named.size)
        val citing = ok("card_progress", """{"bookUid":"textbook"}""").list("cards")
        assertEquals(listOf("Two"), citing.map { it.of("title") })
    }

    @Test
    fun studyTimeSplitsReadingFromPracticeByWeek() = runTest {
        val time = ok("study_time", """{"days":10,"weeklyGoalHours":20,"workspaceId":1}""")

        val last = time.list("periods").last()
        assertEquals("2026-03-09", last.of("start"))
        assertEquals("7200", last.of("readingSeconds"))
        assertEquals("2700", last.of("practiceTotalSeconds"))
        assertEquals("0.14", last.of("weeklyGoalRatio"))
        assertEquals("45", time.of("dailyGoalMinutes"))
        assertEquals("3", time.of("currentStreakDays"))
        assertEquals("day", ok("study_time", """{"groupBy":"day"}""").of("groupBy"))
        listOf(
            """{"groupBy":"year"}""",
            """{"dailyGoalMinutes":0}""",
            """{"weeklyGoalHours":0}""",
            """{"from":"2027-01-01"}""",
        ).forEach { assertTrue(answer("study_time", it).first, it) }
    }
}
