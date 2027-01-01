/*
 * Filename: MetricsTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.metrics

import com.luk3rr.mind.core.reading.PageRanges
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val TODAY = "2026-03-10"
private val BOOK = DocKey.Material(1, 1)
private val EPUB = DocKey.Book("novel")

private fun document(key: DocKey, pages: Int?, lastPage: Int? = null, read: Boolean = false, format: String = "pdf") =
    Document(key, "t", format, null, pages, lastPage, read, null)

private fun facts(
    documents: List<Document> = listOf(document(BOOK, 100, lastPage = 5)),
    pages: List<DayPages> = emptyList(),
    time: List<TimeSlice> = emptyList(),
    since: String? = pages.minOfOrNull { it.day },
) = ReadingFacts(emptyList(), documents.associateBy { it.key }, pages, time, since, emptyList())

private fun day(day: String, pages: String, doc: DocKey = BOOK) = DayPages(day, doc, PageRanges.parse(pages))

private fun reading(day: String, seconds: Int, doc: DocKey = BOOK) = TimeSlice(day, "reading", 1, doc, seconds)

/** The arithmetic of pace, projection, weeks and streaks, on a fixed today. */
class MetricsTest {
    @Test
    fun thePaceCountsOnlyTheDaysSinceThePagesAreRecorded() {
        val all = facts(
            pages = listOf(day("2026-03-07", "1-20"), day("2026-03-10", "21-40")),
            time = listOf(reading("2026-03-01", 9000), reading("2026-03-07", 3600), reading("2026-03-10", 3600)),
        )

        val week = all.window(TODAY, 7) { true }

        assertEquals(4, week.measuredDays)
        assertEquals(40, week.pages)
        assertEquals(20.0, week.pagesPerHour)
        assertEquals(10.0, week.pagesPerDay)
        assertEquals(30.0, week.minutesPerDay)
    }

    @Test
    fun withNothingRecordedThereIsNoPace() {
        val window = facts().window(TODAY, 7) { true }

        assertNull(window.pagesPerHour)
        assertNull(window.pagesPerDay)
    }

    @Test
    fun documentsWithoutFilePagesStayOutOfThePace() {
        val all = facts(
            documents = listOf(document(EPUB, null, format = "epub")),
            pages = listOf(day(TODAY, "1-9", EPUB)),
            time = listOf(reading(TODAY, 600, EPUB)),
        )

        assertEquals(0, all.window(TODAY, 7) { true }.pages)
        assertEquals(0, all.window(TODAY, 7) { true }.seconds)
    }

    @Test
    fun theProjectionComparesWhatIsNeededWithWhatIsBeingDone() {
        val window = PaceWindow(14, "2026-02-25", TODAY, 14, 140, 25_200)

        val plan = project(300, TODAY, "2026-04-09", window, window.pagesPerHour)

        assertEquals(30, plan.daysLeft)
        assertEquals(10.0, plan.requiredPagesPerDay)
        assertEquals(30.0, plan.requiredMinutesPerDay)
        assertEquals(1.0, plan.paceRatio)
        assertEquals(true, plan.onPace)
        assertEquals("2026-04-09", plan.projectedFinish)
        val stalled = project(300, TODAY, "2026-04-09", window.copy(pages = 0), null)
        assertNull(stalled.projectedFinish)
        assertNull(stalled.requiredMinutesPerDay)
        assertEquals(false, stalled.onPace)
    }

    @Test
    fun goingBackDoesNotUndoTheWayAndStartingOverDoes() {
        val back = facts(listOf(document(BOOK, 100, lastPage = 5)), listOf(day(TODAY, "1-60")))
        assertEquals(40, back.progressOf(back.documents.getValue(BOOK)).remaining)

        val over = facts(listOf(document(BOOK, 100, lastPage = 5)), listOf(day(TODAY, "1-100")))
        assertEquals(96, over.progressOf(over.documents.getValue(BOOK)).remaining)
    }

    @Test
    fun whatIsLeftCountsEachDocumentOnceAndSaysWhatIsUnknown() {
        val other = DocKey.Material(1, 2)
        val done = DocKey.Material(1, 3)
        val all = facts(
            listOf(document(BOOK, 100), document(other, null), document(done, 50, read = true)),
        )

        assertEquals(Remaining(100, 3, 1), all.remaining(listOf(BOOK, BOOK, other, done)))
    }

    @Test
    fun weeksStartOnMondayAndDaysOfGoalAreCounted() {
        assertEquals("2026-03-09", weekStart(TODAY))
        assertEquals("2026-03-02", weekStart("2026-03-08"))
        val byDay = mapOf("2026-03-08" to mapOf("reading" to 3600), TODAY to mapOf("cards" to 600))

        val weeks = studyPeriods(byDay, "2026-03-07", TODAY, Grouping.WEEK, 3600)

        assertEquals(listOf("2026-03-07" to 2, "2026-03-09" to 2), weeks.map { it.start to it.days })
        assertEquals(listOf(1, 0), weeks.map { it.goalDays })
        assertEquals(listOf(3600, 600), weeks.map { it.seconds })
        assertEquals(1, studyPeriods(byDay, "2026-03-01", TODAY, Grouping.MONTH, 0).size)
    }

    @Test
    fun theStreakSurvivesADayNotStudiedYet() {
        val days = listOf("2026-02-27", "2026-02-28", "2026-03-01", "2026-03-02", "2026-03-08", "2026-03-09")

        assertEquals(Streak(2, 4), streakOf(days, TODAY))
        assertEquals(Streak(0, 4), streakOf(days, "2026-03-11"))
    }
}
