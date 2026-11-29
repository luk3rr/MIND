/*
 * Filename: PretestAndNotebookTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ErrorsListInput
import com.luk3rr.mind.core.contract.MakeCardInput
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PretestAnswerInput
import com.luk3rr.mind.core.contract.PretestHistoryInput
import com.luk3rr.mind.core.contract.PretestStartInput
import com.luk3rr.mind.core.contract.PretestSummaryInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.ErrorCardRow
import com.luk3rr.mind.core.store.ItemDetail
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.study.MemoryWorkspace.PracticeItem
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MINUTE = 60_000L
private const val THREE_OPTIONS =
    """[{"key":"A","text":"One","why":"No."},{"key":"B","text":" ","why":"Yes."},{"key":"C","text":"Three","why":""}]"""

private fun question(
    id: Int,
    material: Int = 1,
    subtype: String = "multiple_choice",
    status: String = "approved",
    images: String = "",
    options: String = THREE_OPTIONS,
    answer: String = "B",
) = PracticeItem(
    ItemDetail(
        id = id,
        runId = 1,
        kind = "question",
        subtype = subtype,
        payloadJson =
        """{"statement":" Question $id? ","options":$options,"answer":"$answer",""" +
            """"explanation":" Because $id. "$images}""",
        status = status,
        topic = "Topic",
        sourceTitle = "Notes",
        sourcePage = 2,
        quote = "Quote.",
        chunkId = 7,
        pdfMaterialId = null,
        topicId = 3,
        runMaterialId = material,
    ),
    topicId = 3,
    materialId = material,
)

private fun fixedIds(): IdSource {
    var issued = 0
    return IdSource { "round-${++issued}" }
}

private fun workspace(vararg items: PracticeItem) = MemoryWorkspace().apply {
    practiceItems = items.toList()
    pretestMaterials = items.associate { it.detail.id to checkNotNull(it.materialId) }
    topics = mapOf(3 to "Topic")
    materials = mapOf(1 to "Notes", 2 to "Other notes")
}

class PretestAndNotebookTest {
    @Test
    fun aRoundTakesTheQuestionsNeverAnsweredInPracticeAndKeepsTheAskedOnesLast() = runTest {
        val memory = workspace(question(1), question(2), question(3), question(4, material = 2))
        val core = openCore(memory, fixedIds())
        core.practice.answer(PracticeAnswerInput(1, 3, "B")).data()
        val first = core.pretest.start(PretestStartInput(1, 1, 5)).data()
        assertEquals("round-1", first.roundId)
        assertEquals(listOf(1, 2), first.questions.map { it.id })
        assertEquals(2, first.available)
        core.pretest.answer(PretestAnswerInput(1, first.roundId, 1, "A")).data()
        val second = core.pretest.start(PretestStartInput(1, 1, 1)).data()
        assertEquals("round-2", second.roundId)
        assertEquals(listOf(2), second.questions.map { it.id })
        assertEquals(2, second.available)
        val again = core.pretest.start(PretestStartInput(1, 1, 5)).data()
        assertEquals(listOf(2, 1), again.questions.map { it.id })
        assertEquals(1, memory.attempts.size)
    }

    @Test
    fun startingARoundRefusesWhatTheTypeScriptCoreRefuses() = runTest {
        val core = openCore(workspace(question(1)), fixedIds())
        val noMaterial = assertIs<Result.Fail>(core.pretest.start(PretestStartInput(1, 9, 3)))
        assertEquals(ErrorCode.MATERIAL_NOT_FOUND, noMaterial.error.code)
        assertEquals("Não existe material com id 9.", noMaterial.error.message)
        val range = assertIs<Result.Fail>(core.pretest.start(PretestStartInput(1, 1, 21)))
        assertEquals("Use de 1 a 20 questões.", range.error.message)
        assertEquals("count", range.error.fields?.single()?.field)
        val none = assertIs<Result.Fail>(core.pretest.start(PretestStartInput(1, 2, 3)))
        assertEquals("Este material não tem questões para um pré-teste.", none.error.message)
    }

    @Test
    fun answersAreCheckedButTheCorrectionStaysHidden() = runTest {
        val memory = workspace(question(1), question(2, status = "draft"))
        val core = openCore(memory, fixedIds())
        val missing = assertIs<Result.Fail>(core.pretest.answer(PretestAnswerInput(1, "r", 99, "A")))
        assertEquals(ErrorCode.ITEM_NOT_FOUND, missing.error.code)
        val draft = assertIs<Result.Fail>(core.pretest.answer(PretestAnswerInput(1, "r", 2, "A")))
        assertEquals(ErrorCode.ITEM_NOT_FOUND, draft.error.code)
        val wrongKey = assertIs<Result.Fail>(core.pretest.answer(PretestAnswerInput(1, "r", 1, "Z")))
        assertEquals("Use uma destas: A, B, C.", wrongKey.error.fields?.single()?.message)
        core.practice.saveSettings(
            com.luk3rr.mind.core.contract.PracticeSaveSettingsInput(1, confidence = true),
        ).data()
        val noConfidence = assertIs<Result.Fail>(core.pretest.answer(PretestAnswerInput(1, "r", 1, "A")))
        assertEquals("Informe o quanto você está seguro.", noConfidence.error.message)
        core.pretest.answer(PretestAnswerInput(1, "r", 1, "B", seconds = 4.0, confidence = 3)).data()
        val stored = memory.pretest.single()
        assertEquals(true, stored.correct)
        assertEquals(3, stored.confidence)
    }

    @Test
    fun theSummaryAndTheHistoryCountTheRoundsOfAMaterial() = runTest {
        val memory = workspace(question(1), question(2), question(3), question(4, material = 2))
        var now = TEST_NOW
        val core = openCore(memory, fixedIds()) { now }
        for ((round, key) in listOf("r1" to "B", "r2" to "A")) {
            core.pretest.answer(PretestAnswerInput(1, round, 1, key)).data()
            now += MINUTE
            core.pretest.answer(PretestAnswerInput(1, round, 2, "B")).data()
            now += MINUTE
        }
        val summary = core.pretest.summary(PretestSummaryInput(1, "r2")).data()
        assertEquals(2, summary.total)
        assertEquals(1, summary.correct)
        assertEquals("B", summary.entries.first().correctKey)
        assertNull(summary.entries.first().images)
        val missing = assertIs<Result.Fail>(core.pretest.summary(PretestSummaryInput(1, "nope")))
        assertEquals("Rodada não encontrada.", missing.error.message)
        val rounds = core.pretest.history(PretestHistoryInput(1, 1)).data().rounds
        assertEquals(listOf("r2", "r1"), rounds.map { it.roundId })
        assertEquals(listOf(2, 2), rounds.map { it.total })
        assertEquals(listOf(1, 2), rounds.map { it.correct })
        assertEquals("2026-03-10T15:03:00.000Z", rounds.first().answeredAt)
        assertTrue(core.pretest.history(PretestHistoryInput(1, 2)).data().rounds.isEmpty())
    }

    @Test
    fun theCardOfAMissedQuestionRepeatsTheOptionsAndTheAnswer() = runTest {
        val images =
            ""","images":{"statement":[{"hash":"s"}],"option.B":[{"hash":"b"}],"explanation":[{"hash":"e"}]}"""
        val memory = workspace(question(1, images = images), question(2), question(3, status = "draft"))
        val core = openCore(memory)
        val never = assertIs<Result.Fail>(core.notebook.makeCard(MakeCardInput(1, 2)))
        assertEquals("Só é possível virar card uma questão que você errou.", never.error.message)
        val draft = assertIs<Result.Fail>(core.notebook.makeCard(MakeCardInput(1, 3)))
        assertEquals("Só questões aprovadas têm caderno de erros.", draft.error.message)
        val unknown = assertIs<Result.Fail>(core.notebook.makeCard(MakeCardInput(1, 99)))
        assertEquals(ErrorCode.ITEM_NOT_FOUND, unknown.error.code)
        core.practice.answer(PracticeAnswerInput(1, 1, "A")).data()
        val made = core.notebook.makeCard(MakeCardInput(1, 1)).data()
        assertTrue(made.created)
        val card = memory.errorCards.single()
        assertEquals(
            """{"front":"Question 1?\n\nA) One\nB) (imagem)\nC) Three",""" +
                """"back":"Resposta: B)  \n\nBecause 1.","images":{"front":[{"hash":"s"},{"hash":"b"}],""" +
                """"back":[{"hash":"e"}]}}""",
            card.payloadJson,
        )
        val again = core.notebook.makeCard(MakeCardInput(1, 1)).data()
        assertEquals(made.itemId, again.itemId)
        assertEquals(false, again.created)
        assertEquals(1, memory.notebookRuns.size)
    }

    @Test
    fun theTrueOrFalseOfTheExamsBecomesATrueFalseCard() = runTest {
        val options = """[{"key":"C","text":"Certo","why":""},{"key":"E","text":"Errado","why":""}]"""
        val memory = workspace(
            question(1, subtype = "certo_errado", options = options, answer = "C"),
            question(2, subtype = "certo_errado", options = options, answer = "E"),
        )
        val core = openCore(memory)
        core.practice.answer(PracticeAnswerInput(1, 1, "E")).data()
        core.practice.answer(PracticeAnswerInput(1, 2, "C")).data()
        core.notebook.makeCard(MakeCardInput(1, 1)).data()
        core.notebook.makeCard(MakeCardInput(1, 2)).data()
        assertEquals(
            listOf(
                """{"front":"Question 1?","back":"Verdadeiro. Because 1."}""",
                """{"front":"Question 2?","back":"Falso. Because 2."}""",
            ),
            memory.errorCards.map { it.payloadJson },
        )
    }

    @Test
    fun theNotebookListsTheLatestErrorFirstAndCountsEverythingEvenWhenFiltered() = runTest {
        val memory = workspace()
        memory.errorCards =
            listOf(
                ErrorCardRow(
                    10, """{"front":"From a question","images":{"front":[{"hash":"a"},{"hash":"b"}]}}""", "T",
                    "Notes", 4, "Q.", "error_note", "2026-03-01T00:00:00.000Z", 9,
                ),
            )
        memory.failedCards =
            listOf(
                ErrorCardRow(
                    11, """{"front":"Failed once"}""", null, "Notes", null, "", "generated",
                    "2026-02-01T00:00:00.000Z", null,
                ),
                ErrorCardRow(
                    12, """{"front":"Failed twice"}""", null, "Notes", null, "", "generated",
                    "2026-02-01T00:00:00.000Z", null,
                ),
            )
        memory.reviews =
            listOf(
                ReviewLogRow(11, 1, "2026-03-02T00:00:00.000Z", null, null, "2026-03-02", 1),
                ReviewLogRow(12, 1, "2026-03-02T00:00:00.000Z", null, null, "2026-03-02", 2),
                ReviewLogRow(12, 1, "2026-03-03T00:00:00.000Z", null, null, "2026-03-03", 3),
            )
        val list = openCore(memory).notebook.list(ErrorsListInput(1)).data()
        assertEquals(listOf(12, 11, 10), list.entries.map { it.itemId })
        assertEquals(2, list.entries.first().failures)
        assertEquals(2, list.entries.last().imageCount)
        assertEquals("""{"materialId":9,"page":4,"quote":"Q."}""", list.entries.last().pdfSource.toString())
        assertEquals(true, list.entries.last().fromQuestion)
        assertEquals(3, list.counts.total)
        assertEquals(1, list.counts.fromQuestions)
        assertEquals(2, list.counts.failedCards)
        assertEquals("2026-03-01T00:00:00.000Z", list.entries.last().lastErrorAt)
    }
}
