/*
 * Filename: PracticeApiTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.contract.MixBy
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.contract.OpenFeedbackInput
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.PracticeNextInput
import com.luk3rr.mind.core.contract.PracticeSaveSettingsInput
import com.luk3rr.mind.core.contract.ReleaseBlockInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStatus
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.store.ItemDetail
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.study.MemoryWorkspace.PracticeItem
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MINUTE = 60_000L
private const val HOUR = 3_600_000L

private fun question(
    id: Int,
    topic: Int? = 1,
    material: Int? = 1,
    status: String = "approved",
    kind: String = "question",
    subtype: String = "multiple_choice",
    images: String = "",
    chunk: Int? = null,
    pdf: Int? = null,
) = PracticeItem(
    ItemDetail(
        id = id,
        runId = 1,
        kind = kind,
        subtype = subtype,
        payloadJson =
        """{"statement":"Question $id?","options":[{"key":"A","text":"One","why":"No."},""" +
            """{"key":"B","text":"Two","why":"Yes."}],"answer":"B","explanation":"Because $id."$images}""",
        status = status,
        topic = topic?.let { "Topic $it" },
        sourceTitle = "Notes",
        sourcePage = 3,
        quote = "A quote.",
        chunkId = chunk,
        pdfMaterialId = pdf,
    ),
    topic,
    material,
)

private fun workspace(vararg items: PracticeItem) = MemoryWorkspace().apply { practiceItems = items.toList() }

class PracticeApiTest {
    @Test
    fun theQueueGoesFromUnseenToWrongToRightOnlyWhenRedoing() = runTest {
        val memory = workspace(question(1), question(2), question(3), question(4))
        val core = openCore(memory)
        val practice = core.practice
        practice.answer(PracticeAnswerInput(1, 2, "A")).data()
        practice.answer(PracticeAnswerInput(1, 3, "B")).data()
        val first = practice.next(PracticeNextInput(1)).data()
        assertEquals(1, first.question?.item?.id)
        assertEquals(0, first.question?.attempts)
        assertNull(first.question?.lastCorrect)
        assertEquals(2, first.counts.unseen)
        assertEquals(1, first.counts.retry)
        assertEquals(3, first.counts.toPractice)
        val afterUnseen = practice.next(PracticeNextInput(1, exclude = listOf(1, 4))).data()
        assertEquals(2, afterUnseen.question?.item?.id)
        assertEquals(false, afterUnseen.question?.lastCorrect)
        val redo = practice.next(PracticeNextInput(1, redo = true, exclude = listOf(1, 2, 4))).data()
        assertEquals(3, redo.question?.item?.id)
        assertEquals(true, redo.question?.lastCorrect)
        val none = practice.next(PracticeNextInput(1, exclude = listOf(1, 2, 4))).data()
        assertNull(none.question)
        assertNull(none.mixKey)
    }

    @Test
    fun aMixedQueueRotatesTheGroupsInsideEachPart() = runTest {
        val memory = workspace(
            question(1, topic = 1, material = 1),
            question(2, topic = 1, material = 1),
            question(3, topic = 2, material = 2),
            question(4, topic = null, material = null),
        )
        val practice = openCore(memory).practice
        var key: String? = null
        val shown = mutableListOf<Int>()
        repeat(4) {
            val out = practice.next(PracticeNextInput(1, exclude = shown, mix = MixRequest(MixBy.TOPIC, key))).data()
            shown += checkNotNull(out.question).item.id
            key = out.mixKey
        }
        assertEquals(listOf(1, 3, 4, 2), shown)
        assertEquals("t:1", key)
        val byMaterial = practice.next(PracticeNextInput(1, mix = MixRequest(MixBy.MATERIAL, "m:1"))).data()
        assertEquals(3, byMaterial.question?.item?.id)
        assertEquals("m:2", byMaterial.mixKey)
    }

    @Test
    fun theFiltersLimitTheQueueAndTheCounts() = runTest {
        val memory = workspace(
            question(1, topic = 1, material = 1),
            question(2, topic = 2, material = 2, subtype = "true_false"),
            question(3, status = "draft"),
            question(4, kind = "card"),
        )
        val practice = openCore(memory).practice
        assertEquals(2, practice.counts(PracticeCountsInput(1)).data().unseen)
        assertEquals(1, practice.counts(PracticeCountsInput(1, StudyFilter(topicId = 2))).data().unseen)
        assertEquals(1, practice.counts(PracticeCountsInput(1, StudyFilter(materialId = 1))).data().unseen)
        assertEquals(1, practice.counts(PracticeCountsInput(1, StudyFilter(subtype = "true_false"))).data().unseen)
        assertEquals(2, practice.facets(WorkspaceOnlyInput(1)).data().questions)
    }

    @Test
    fun theDayCountsAreTheAnswersOfTheStudyDay() = runTest {
        val memory = workspace(question(1), question(2))
        val practice = openCore(memory).practice
        practice.answer(PracticeAnswerInput(1, 1, "B")).data()
        practice.answer(PracticeAnswerInput(1, 2, "A")).data()
        val counts = practice.counts(PracticeCountsInput(1)).data()
        assertEquals(2, counts.answeredToday)
        assertEquals(1, counts.correctToday)
    }

    @Test
    fun answeringRefusesWhatTheTypeScriptCoreRefuses() = runTest {
        val memory = workspace(question(1), question(2, status = "draft"), question(3, kind = "card"))
        val practice = openCore(memory).practice
        assertEquals(
            ErrorCode.ITEM_NOT_FOUND,
            assertIs<Result.Fail>(practice.answer(PracticeAnswerInput(1, 99, "A"))).error.code,
        )
        assertEquals(
            ErrorCode.ITEM_NOT_FOUND,
            assertIs<Result.Fail>(practice.answer(PracticeAnswerInput(1, 3, "A"))).error.code,
        )
        val draft = assertIs<Result.Fail>(practice.answer(PracticeAnswerInput(1, 2, "A")))
        assertEquals("Só questões aprovadas podem ser respondidas.", draft.error.message)
        val wrongKey = assertIs<Result.Fail>(practice.answer(PracticeAnswerInput(1, 1, "Z")))
        assertEquals("Escolha uma das alternativas.", wrongKey.error.message)
        assertEquals("Use uma destas: A, B.", wrongKey.error.fields?.single()?.message)
        assertTrue(memory.attempts.isEmpty())
    }

    @Test
    fun theConfidenceIsRequiredOnlyWhenTheSettingAsksForIt() = runTest {
        val practice = openCore(workspace(question(1))).practice
        practice.saveSettings(PracticeSaveSettingsInput(1, confidence = true)).data()
        val missing = assertIs<Result.Fail>(practice.answer(PracticeAnswerInput(1, 1, "B")))
        assertEquals("Informe o quanto você está seguro.", missing.error.message)
        assertEquals("confidence", missing.error.fields?.single()?.field)
        assertNotNull(practice.answer(PracticeAnswerInput(1, 1, "B", confidence = 2)).data().feedback)
    }

    @Test
    fun immediateFeedbackComesWithTheAnswerAndIsAlreadySeen() = runTest {
        val images = ""","images":{"statement":[{"hash":"h"}],"explanation":[{"hash":"e"}]}"""
        val memory = workspace(question(1, images = images))
        val practice = openCore(memory).practice
        val answer = practice.answer(PracticeAnswerInput(1, 1, "A", seconds = 12.5)).data()
        val feedback = checkNotNull(answer.feedback)
        assertEquals(false, feedback.correct)
        assertEquals("B", feedback.correctKey)
        assertEquals("Because 1.", feedback.explanation)
        assertEquals(listOf("No.", "Yes."), feedback.options.map { it.why })
        assertNotNull(feedback.images)
        assertEquals(answer.releaseAt, "2026-03-10T15:00:00.000Z")
        assertEquals(0, practice.pendingCount(WorkspaceOnlyInput(1)).data().count)
        val stored = memory.attempts.single().row
        assertEquals(12.5, stored.seconds)
        assertEquals("2026-03-10", stored.day)
        assertEquals(stored.releaseAt, stored.seenAt)
    }

    @Test
    fun theQuestionHidesTheAnswerAndTheCommentAndKeepsOnlyThePicturesBeforeTheAnswer() = runTest {
        val images =
            ""","images":{"statement":[{"hash":"s"}],"option.A":[],""" +
                """"option.B":[{"hash":"b"}],"explanation":[{"hash":"e"}]}"""
        val practice = openCore(workspace(question(1, images = images))).practice
        val view = checkNotNull(practice.next(PracticeNextInput(1)).data().question).item
        assertEquals(listOf("A", "B"), view.options.map { it.key })
        assertEquals(setOf("statement", "option.B"), view.images?.keys)
        val plain = openCore(workspace(question(2))).practice.next(PracticeNextInput(1)).data().question
        assertNull(plain?.item?.images)
    }

    @Test
    fun feedbackAtTheEndOfTheBlockWaitsUntilItIsReleased() = runTest {
        val memory = workspace(question(1), question(2))
        val core = openCore(memory)
        val practice = core.practice
        practice.saveSettings(PracticeSaveSettingsInput(1, feedback = FeedbackMode.BLOCK)).data()
        val first = practice.answer(PracticeAnswerInput(1, 1, "A")).data()
        val second = practice.answer(PracticeAnswerInput(1, 2, "B")).data()
        assertNull(first.feedback)
        assertNull(first.releaseAt)
        assertEquals(0, practice.pendingCount(WorkspaceOnlyInput(1)).data().count)
        val released = practice.releaseBlock(ReleaseBlockInput(1, listOf(second.attemptId, first.attemptId))).data()
        assertEquals(listOf(second.attemptId, first.attemptId), released.entries.map { it.attemptId })
        assertTrue(memory.attempts.all { it.row.seenAt != null && it.row.releaseAt != null })
        val unknown = assertIs<Result.Fail>(practice.releaseBlock(ReleaseBlockInput(1, listOf(999))))
        assertEquals("Resposta não encontrada.", unknown.error.message)
        assertEquals("Não existe resposta com id 999.", unknown.error.fields?.single()?.message)
    }

    @Test
    fun abandonedFeedbackIsReleasedAndThenOpenedInOrderWithTheLimit() = runTest {
        val memory = workspace(question(1), question(2), question(3))
        var now = TEST_NOW
        val core = openCore(memory) { now }
        val practice = core.practice
        practice.saveSettings(PracticeSaveSettingsInput(1, feedback = FeedbackMode.BLOCK)).data()
        for (id in 1..3) {
            practice.answer(PracticeAnswerInput(1, id, "A")).data()
            now += MINUTE
        }
        assertEquals(3, practice.releaseAbandoned(WorkspaceOnlyInput(1)).data().released)
        assertEquals(0, practice.releaseAbandoned(WorkspaceOnlyInput(1)).data().released)
        now += MINUTE
        assertEquals(3, practice.pendingCount(WorkspaceOnlyInput(1)).data().count)
        val one = practice.openFeedback(OpenFeedbackInput(1, limit = 1)).data()
        assertEquals(listOf(1), one.entries.map { it.itemId })
        assertEquals(2, one.remaining)
        val rest = practice.openFeedback(OpenFeedbackInput(1)).data()
        assertEquals(listOf(2, 3), rest.entries.map { it.itemId })
        assertEquals(0, rest.remaining)
        assertTrue(practice.openFeedback(OpenFeedbackInput(1)).data().entries.isEmpty())
    }

    @Test
    fun feedbackForTheNextDayIsReleasedWhenTheStudyDayTurnsOver() = runTest {
        val memory = workspace(question(1))
        var now = TEST_NOW
        val practice = openCore(memory) { now }.practice
        practice.saveSettings(PracticeSaveSettingsInput(1, feedback = FeedbackMode.NEXT_DAY)).data()
        val answer = practice.answer(PracticeAnswerInput(1, 1, "A")).data()
        assertEquals("2026-03-11T04:00:00.000Z", answer.releaseAt)
        assertNull(answer.feedback)
        now += 12 * HOUR
        assertEquals(0, practice.pendingCount(WorkspaceOnlyInput(1)).data().count)
        now += 12 * HOUR
        assertEquals(1, practice.pendingCount(WorkspaceOnlyInput(1)).data().count)
    }

    @Test
    fun theSettingsStartAtTheDefaultsAndKeepWhatWasSaved() = runTest {
        val practice = openCore(workspace()).practice
        val first = practice.settings(WorkspaceOnlyInput(1)).data()
        assertEquals(FeedbackMode.IMMEDIATE, first.settings.feedback)
        assertEquals(false, first.settings.confidence)
        assertEquals(first.defaults, first.settings)
        practice.saveSettings(PracticeSaveSettingsInput(1, feedback = FeedbackMode.BLOCK, interleave = true)).data()
        val saved = practice.saveSettings(PracticeSaveSettingsInput(1)).data()
        assertEquals(FeedbackMode.BLOCK, saved.feedback)
        assertEquals(true, saved.interleave)
        assertEquals(false, saved.confidence)
        assertEquals(first.defaults, practice.settings(WorkspaceOnlyInput(1)).data().defaults)
    }

    @Test
    fun theSourceOfAPdfQuestionComesWithTheFeedback() = runTest {
        val practice = openCore(workspace(question(1, chunk = 5, pdf = 9))).practice
        val feedback = checkNotNull(practice.answer(PracticeAnswerInput(1, 1, "B")).data().feedback)
        assertEquals("""{"materialId":9,"page":3,"quote":"A quote."}""", feedback.pdfSource.toString())
        assertTrue(feedback.correct)
        val other = openCore(workspace(question(1))).practice
        assertNull(checkNotNull(other.answer(PracticeAnswerInput(1, 1, "B")).data().feedback).pdfSource)
    }

    @Test
    fun answeringIsRegisteredAsActivityOfThePractice() = runTest {
        val core = openCore(workspace(question(1)))
        core.practice.answer(PracticeAnswerInput(1, 1, "B")).data()
        core.time.activity(TimeActivityInput(1, ActivitySource.PRACTICE)).data()
        val state = core.time.state(WorkspaceOnlyInput(1)).data()
        assertEquals(TimeStatus.RUNNING, state.status)
        assertEquals(TimeSource.PRACTICE, state.source)
    }
}
