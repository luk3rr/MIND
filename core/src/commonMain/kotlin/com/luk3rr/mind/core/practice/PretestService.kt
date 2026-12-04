/*
 * Filename: practice/PretestService.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.practice

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.PretestAnswerInput
import com.luk3rr.mind.core.contract.PretestHistory
import com.luk3rr.mind.core.contract.PretestRound
import com.luk3rr.mind.core.contract.PretestRoundInfo
import com.luk3rr.mind.core.contract.PretestSummary
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.AttemptRow
import com.luk3rr.mind.core.store.NewPretestAttempt
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore

private const val MAX_ROUND = 20
private const val NO_QUESTION = "Este material não tem questões para um pré-teste."
private const val PICK_OPTION = "Escolha uma das alternativas."
private const val ASK_CONFIDENCE = "Informe o quanto você está seguro."
private const val CONFIDENCE_HELP = "Escolha chute, acho que sei ou tenho certeza."

private fun notAQuestion(itemId: Int) = fail(ErrorCode.ITEM_NOT_FOUND, "Não existe questão com id $itemId.")

/**
 * Pre-test rounds: questions of a material answered before studying it. The answers are kept apart from the practice,
 * so nothing here ever counts as practice.
 */
internal class PretestService(private val clock: Clock, private val tz: TzOffset, private val ids: IdSource) {
    /** The eligible questions of the material: those that never appeared in a round come first. */
    private suspend fun eligible(store: WorkspaceStore, materialId: Int): List<Int> {
        val all = store.eligibleQuestions(materialId)
        val asked = store.askedQuestions()
        return all.filter { it !in asked } + all.filter { it in asked }
    }

    suspend fun start(store: WorkspaceStore, materialId: Int, count: Int): Result<PretestRound> {
        if (!store.materialExists(materialId)) {
            return fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id $materialId.")
        }
        if (count < 1 || count > MAX_ROUND) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "Use de 1 a $MAX_ROUND questões.",
                listOf(FieldError("count", "Use de 1 a $MAX_ROUND.")),
            )
        }
        val found = eligible(store, materialId)
        if (found.isEmpty()) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                NO_QUESTION,
                listOf(FieldError("count", "Gere e aprove questões deste material primeiro.")),
            )
        }
        val questions =
            found.take(count).map { id ->
                val detail = store.itemDetail(id) ?: return notAQuestion(id)
                QuestionViews.view(QuestionViews.info(detail))
            }
        return Result.Ok(PretestRound(ids.newId(), questions, found.size))
    }

    /** Records an answer of a round without telling whether it was right. */
    suspend fun answer(store: WritableWorkspaceStore, input: PretestAnswerInput): Result<EmptyOutput> {
        val detail = store.itemDetail(input.itemId)
        if (detail == null || detail.kind != "question" || detail.status != "approved") {
            return notAQuestion(input.itemId)
        }
        val info = QuestionViews.info(detail)
        if (info.options.none { it.key == input.answer }) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                PICK_OPTION,
                listOf(FieldError("answer", "Use uma destas: ${info.options.joinToString(", ") { it.key }}.")),
            )
        }
        if (input.confidence == null && PracticeSettingsRules.read(store).confidence) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                ASK_CONFIDENCE,
                listOf(FieldError("confidence", CONFIDENCE_HELP)),
            )
        }
        val moment = clock()
        store.write {
            insertPretestAttempt(
                NewPretestAttempt(
                    itemId = input.itemId,
                    roundId = input.roundId,
                    answer = input.answer,
                    correct = input.answer == info.answer,
                    confidence = input.confidence,
                    seconds = input.seconds,
                    answeredAt = Iso.format(moment),
                    day = StudyDay.of(moment, tz),
                ),
            )
        }
        return Result.Ok(EmptyOutput())
    }

    /** The rounds the student answered for a material, the one answered last first. */
    suspend fun history(store: WorkspaceStore, materialId: Int): PretestHistory {
        val rounds = LinkedHashMap<String, PretestRoundInfo>()
        for (row in store.pretestHistory(materialId)) {
            val before = rounds.remove(row.roundId) ?: PretestRoundInfo(row.roundId, row.answeredAt, 0, 0)
            val latest = if (row.answeredAt > before.answeredAt) row.answeredAt else before.answeredAt
            // Putting the round back moves it to the end, so the last round to be answered is the last key.
            rounds[row.roundId] =
                before.copy(
                    answeredAt = latest,
                    total = before.total + 1,
                    correct = before.correct + if (row.correct) 1 else 0,
                )
        }
        return PretestHistory(rounds.values.reversed())
    }

    /** The score and the feedback of a round, once the student is done. */
    suspend fun summary(store: WorkspaceStore, roundId: String): Result<PretestSummary> {
        val rows = store.pretestRound(roundId)
        if (rows.isEmpty()) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                "Rodada não encontrada.",
                listOf(FieldError("roundId", "Não há respostas nesta rodada.")),
            )
        }
        val entries =
            rows.map { row ->
                val detail = store.itemDetail(row.itemId) ?: return notAQuestion(row.itemId)
                val attempt = AttemptRow(row.id, row.itemId, row.answer, row.correct, row.confidence, row.answeredAt)
                QuestionViews.summaryFeedback(QuestionViews.info(detail), attempt)
            }
        return Result.Ok(PretestSummary(entries.size, entries.count { it.correct }, entries))
    }
}
