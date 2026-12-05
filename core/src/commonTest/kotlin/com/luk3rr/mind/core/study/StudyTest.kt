/*
 * Filename: StudyTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.FsrsParameters
import com.luk3rr.mind.core.fsrs.FsrsScheduler
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.EmptyLibraryReads
import com.luk3rr.mind.core.store.EmptyNotebookReads
import com.luk3rr.mind.core.store.EmptyPracticeReads
import com.luk3rr.mind.core.store.EmptyReviewReads
import com.luk3rr.mind.core.store.EmptyStatsReads
import com.luk3rr.mind.core.store.EmptyStudyReads
import com.luk3rr.mind.core.store.EmptyTimeReads
import com.luk3rr.mind.core.store.ItemDetail
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.LibraryReads
import com.luk3rr.mind.core.store.NotebookReads
import com.luk3rr.mind.core.store.PracticeReads
import com.luk3rr.mind.core.store.PretestReads
import com.luk3rr.mind.core.store.ReviewReads
import com.luk3rr.mind.core.store.StatsReads
import com.luk3rr.mind.core.store.StudyReads
import com.luk3rr.mind.core.store.TimeReads
import com.luk3rr.mind.core.store.TopicReads
import com.luk3rr.mind.core.store.WorkspaceStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val MINUTE = 60_000L
private const val HOUR = 3_600_000L
private const val DAY = 86_400_000L

private fun card(id: Int, subtype: String, payload: String, kind: String = "card") = ItemRow(
    id = id,
    kind = kind,
    subtype = subtype,
    payloadJson = payload,
    status = "approved",
    topicId = null,
    topic = "Biology",
    materialId = null,
    material = null,
    edited = false,
    createdAt = "x",
    origin = "generated",
    sourceTitle = "Notes",
    sourcePage = 3,
    hasPdf = false,
)

private class FakeStore(
    private val items: List<ItemRow> = emptyList(),
    private val states: Map<Int, CardScheduleRow> = emptyMap(),
    private val settings: Map<String, String> = emptyMap(),
    private val details: Map<Int, ItemDetail> = emptyMap(),
) : WorkspaceStore,
    StudyReads by EmptyStudyReads,
    PracticeReads by EmptyPracticeReads,
    PretestReads by EmptyNotebookReads,
    NotebookReads by EmptyNotebookReads,
    TopicReads by EmptyNotebookReads,
    LibraryReads by EmptyLibraryReads,
    ReviewReads by EmptyReviewReads,
    TimeReads by EmptyTimeReads,
    StatsReads by EmptyStatsReads {
    override suspend fun materialUid(materialId: Int): String? = null

    override suspend fun appliedMigrations() = emptyList<String>()

    override suspend fun items() = items

    override suspend fun cardState(itemId: Int) = states[itemId]

    override suspend fun item(id: Int) = items.firstOrNull { it.id == id }

    override suspend fun meta() = settings

    override suspend fun itemDetail(id: Int) = details[id]

    override fun close() = Unit
}

class IntervalsTest {
    @Test
    fun formatsWaitsAsRecorded() {
        assertEquals("< 1 min", formatInterval(30_000))
        assertEquals("1 min", formatInterval(MINUTE))
        assertEquals("2 min", formatInterval(150_000)) // 2.5 rounds to the even number
        assertEquals("6 min", formatInterval(330_000))
        assertEquals("1 h", formatInterval(HOUR))
        assertEquals("2 d", formatInterval(2 * DAY))
        assertEquals("29 d", formatInterval(29 * DAY))
        assertEquals("1 mês", formatInterval(30 * DAY))
        assertEquals("2 meses", formatInterval(60 * DAY))
        assertEquals("1,0 ano", formatInterval(365 * DAY))
        assertEquals("1,5 anos", formatInterval(548 * DAY))
        assertEquals("2,0 anos", formatInterval(730 * DAY))
        assertEquals("< 1 min", formatInterval(-5))
    }
}

class SettingsTest {
    @Test
    fun parsesLearningSteps() {
        assertEquals(listOf("1m", "10m"), parseSteps("1m 10m"))
        assertEquals(listOf("1m", "1h", "2d"), parseSteps("1m, 1h; 2d"))
        assertNull(parseSteps("0m"))
        assertNull(parseSteps("10x"))
        assertNull(parseSteps("1m 2m 3m 4m 5m 6m"))
        assertEquals(emptyList(), parseSteps(""))
    }

    @Test
    fun readsTheSchedulerSettingsWithTheDefaultsOfTheApp() {
        val defaults = parametersFrom(emptyMap())
        assertEquals(FsrsParameters(enableFuzz = true), defaults)
        val custom =
            parametersFrom(
                mapOf(
                    "desired_retention" to "0.85",
                    "maximum_interval" to "365",
                    "learning_steps" to "5m 30m",
                    "relearning_steps" to "bad",
                    "enable_fuzz" to "false",
                ),
            )
        assertEquals(0.85, custom.requestRetention)
        assertEquals(365, custom.maximumInterval)
        assertEquals(listOf("5m", "30m"), custom.learningSteps)
        assertEquals(emptyList(), custom.relearningSteps)
        assertFalse(custom.enableFuzz)
    }

    @Test
    fun splitsAClozeIntoPiecesWithGaps() {
        val (front, back) = cardSides("cloze", "The {{c1::cell}} has a {{c2::nucleus}}.", " extra ")
        assertEquals(listOf("The ", "[…]", " has a ", "[…]", "."), front.map { it.text })
        assertEquals(listOf(false, true, false, true, false), front.map { it.hit })
        assertEquals(listOf("The ", "cell", " has a ", "nucleus", ".", "\n\nextra"), back.map { it.text })
        val (plainFront, plainBack) = cardSides("qa", "F", "B")
        assertEquals(listOf("F"), plainFront.map { it.text })
        assertEquals(listOf("B"), plainBack.map { it.text })
        assertTrue(cardSides("cloze", "no gaps", "").first.single().let { !it.hit })
    }
}

class StudyServiceTest {
    private val service = StudyService { NOW }
    private val payload = """{"front":"What is **ATP**?","back":"Energy $\\to$ cells"}"""

    @Test
    fun aNewCardHasThePreviewOfTheStepsAndIsMarkedNew() = runTest {
        val view = assertIs<Result.Ok<*>>(service.cardView(FakeStore(listOf(card(1, "qa", payload))), 1)).data
        val text = view.toString()
        assertTrue(text.contains("isNew=true"))
        assertTrue(text.contains("again=1 min"))
    }

    @Test
    fun aStoredCardUsesItsSchedule() = runTest {
        val schedule = FsrsScheduler().review(null, Rating.GOOD, NOW)
        val row =
            CardScheduleRow(1, schedule.fsrsJson, schedule.due, schedule.state, schedule.reps, schedule.lapses)
        val store = FakeStore(listOf(card(1, "qa", payload)), mapOf(1 to row), mapOf("enable_fuzz" to "false"))
        val view = assertIs<Result.Ok<*>>(service.cardView(store, 1)).data
        assertTrue(view.toString().contains("isNew=false"))
        val outcome = assertIs<Result.Ok<ReviewOutcome>>(service.previewReview(store, 1, Rating.GOOD)).data
        assertEquals(2, outcome.reps)
        assertEquals(CardState.REVIEW, outcome.state)
    }

    @Test
    fun aQuestionShowsItsStatementAndExplanation() = runTest {
        val question = card(2, "multiple_choice", """{"statement":"S?","explanation":"E"}""", kind = "question")
        val view = assertIs<Result.Ok<*>>(service.cardView(FakeStore(listOf(question)), 2)).data
        assertTrue(view.toString().contains("text=S?"))
        assertTrue(view.toString().contains("text=E"))
    }

    @Test
    fun anItemThatDoesNotExistIsNotFound() = runTest {
        val store = FakeStore()
        assertEquals(ErrorCode.ITEM_NOT_FOUND, assertIs<Result.Fail>(service.cardView(store, 9)).error.code)
        assertEquals(
            ErrorCode.ITEM_NOT_FOUND,
            assertIs<Result.Fail>(service.previewReview(store, 9, Rating.EASY)).error.code,
        )
    }

    @Test
    fun aBrokenPayloadGivesEmptyText() = runTest {
        val view = assertIs<Result.Ok<*>>(service.cardView(FakeStore(listOf(card(3, "qa", "not json"))), 3)).data
        assertTrue(view.toString().contains("text="))
    }
}

class CardSourceTest {
    private fun detail(pdf: Int?) =
        ItemDetail(1, 1, "card", "qa", "{}", "approved", null, "Notes", 3, "the quote", 7, pdf)

    private suspend fun source(pdf: Int?): JsonElement? {
        val store = FakeStore(listOf(card(1, "qa", "{}")), details = mapOf(1 to detail(pdf)))
        return assertIs<Result.Ok<CardView>>(StudyService { NOW }.cardView(store, 1)).data.pdfSource
    }

    @Test
    fun aCardCitingAPageOfAPdfSaysWhereToSeeIt() = runTest {
        assertEquals(
            Json.parseToJsonElement("""{"materialId":4,"page":3,"quote":"the quote"}"""),
            source(4),
        )
        assertNull(source(null))
    }
}
