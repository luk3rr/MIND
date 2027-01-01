/*
 * Filename: McpReadingLogTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.MetricsApi
import com.luk3rr.mind.core.contract.Result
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

private val ALPHA = DocKey.Material(1, 1)
private val OLD = DocKey.Material(2, 1)
private val NOVEL = DocKey.Book("novel")

private fun document(key: DocKey, title: String, format: String = "pdf", pages: Int? = 100) =
    Document(key, title, format, "indexed", pages, null, false, null)

private fun day(day: String, doc: DocKey, pages: String) = DayPages(day, doc, PageRanges.parse(pages))

private fun reading(day: String, doc: DocKey, seconds: Int) =
    TimeSlice(day, "reading", (doc as? DocKey.Material)?.workspaceId, doc, seconds)

private val FACTS = ReadingFacts(
    workspaces = listOf(WorkspaceFacts(1, "Statistics", false, 60), WorkspaceFacts(2, "Past", true, 60)),
    documents = listOf(
        document(ALPHA, "Alpha"),
        document(OLD, "Old"),
        document(NOVEL, "Novel", "epub", null),
    ).associateBy { it.key },
    pages = listOf(day("2026-03-08", ALPHA, "1-10"), day("2026-03-09", NOVEL, "2-3"), day("2026-03-09", OLD, "1")),
    time = listOf(
        reading("2026-03-07", ALPHA, 90),
        reading("2026-03-08", ALPHA, 600),
        TimeSlice("2026-03-08", "cards", 1, ALPHA, 999),
    ),
    trackingSince = "2026-03-08",
    unavailable = listOf("Workspace Newer: it is of a newer version."),
)

/** The raw series of reading, over made-up facts. */
class McpReadingLogTest {
    private val planning = Planning()
    private val core = object : CoreApi by planning.core {
        override val metrics = object : MetricsApi {
            override suspend fun facts(): Result<ReadingFacts> = Result.Ok(FACTS)

            override suspend fun readDates(workspaceId: Int): Result<Map<Int, String>> = Result.Ok(emptyMap())
        }
        override val mentions: MentionsApi = object : MentionsApi by NoMentions {
            override suspend fun index(): Result<MentionIndex> = Result.Ok(
                MentionIndex(listOf(MentionTarget(MentionKind.BOOK, "novel", "Novel", "Acervo"))),
            )
        }

        override fun studyDay(daysAgo: Int): String = "2026-03-" + "${10 - daysAgo}".padStart(2, '0')
    }
    private val server = McpServer(McpToolbox(core), "1.0.0", { false }, {}, { 0 })

    private suspend fun answer(arguments: String): Pair<Boolean, String> {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"reading_log","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(server.handle(request)!!).jsonObject.getValue("result").jsonObject
        val text = result.getValue("content").jsonArray.single().jsonObject.getValue("text").jsonPrimitive.content
        return result.getValue("isError").jsonPrimitive.boolean to text
    }

    private suspend fun log(arguments: String = "{}"): JsonObject {
        val (failed, text) = answer(arguments)
        assertTrue(!failed, text)
        return Json.parseToJsonElement(text).jsonObject
    }

    private fun JsonObject.of(key: String) =
        getValue(key).let { if (it is JsonNull) "null" else it.jsonPrimitive.content }

    private fun JsonObject.rows() = getValue("rows").jsonArray.map { it.jsonObject }

    private fun JsonObject.days() = rows().map { "${it.of("day")} ${it.of("title")} ${it.of("pages")}" }

    @Test
    fun archivedWorkspacesAreLeftOutUnlessAskedAndOnlyReadingTimeCounts() = runTest {
        val all = log()
        assertEquals(
            listOf("2026-03-07 Alpha null", "2026-03-08 Alpha 10", "2026-03-09 Novel 2"),
            all.days(),
        )
        assertEquals("690", all.of("totalSeconds"))
        assertEquals("true", all.rows().last().of("pagesApproximate"))
        assertEquals(1, all.getValue("unavailable").jsonArray.size)
        assertEquals(4, log("""{"includeArchived":true}""").rows().size)
    }

    @Test
    fun aWorkspaceABookOrAMaterialNarrowsTheSeries() = runTest {
        assertEquals(2, log("""{"workspaceId":1}""").rows().size)
        assertEquals(1, log("""{"workspaceId":2}""").rows().size)
        assertEquals(listOf("2026-03-09 Novel 2"), log("""{"bookUid":"novel"}""").days())
        assertEquals(2, log("""{"workspaceId":1,"materialId":1,"from":"2026-03-07","to":"2026-03-08"}""").rows().size)
    }

    @Test
    fun whatMakesNoSenseIsRefused() = runTest {
        listOf(
            """{"days":0}""",
            """{"days":2,"from":"2026-03-01"}""",
            """{"from":"2026-02-30"}""",
            """{"from":"2026-03-09","to":"2026-03-01"}""",
            """{"materialId":1}""",
            """{"bookUid":"novel","taskUid":"x"}""",
            """{"taskUid":"missing"}""",
        ).forEach { assertTrue(answer(it).first, it) }
    }
}
