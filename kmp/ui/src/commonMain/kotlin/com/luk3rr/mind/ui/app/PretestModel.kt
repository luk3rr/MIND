/*
 * Filename: PretestModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.PretestAnswerInput
import com.luk3rr.mind.core.contract.PretestHistoryInput
import com.luk3rr.mind.core.contract.PretestRoundInfo
import com.luk3rr.mind.core.contract.PretestStartInput
import com.luk3rr.mind.core.contract.PretestSummary
import com.luk3rr.mind.core.contract.PretestSummaryInput
import com.luk3rr.mind.core.contract.QuestionView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeActivityInput
import kotlin.math.round

private const val MS_PER_SECOND = 1000.0
private const val ROUND_TO = 10.0

/** Where the person is in the pre-test of a material. */
sealed interface PretestStage {
    /** Choosing how many questions the round has. */
    data object Choosing : PretestStage

    /** Answering: the question being shown and how many were answered. */
    data class Answering(val round: String, val questions: List<QuestionView>, val position: Int) : PretestStage

    data class Summary(val summary: PretestSummary) : PretestStage

    data class History(val rounds: List<PretestRoundInfo>) : PretestStage
}

/** The pre-test of one material: a round of questions answered before studying it, kept apart from the practice. */
class PretestModel(
    private val core: CoreApi,
    private val workspaceId: Int,
    private val materialId: Int,
    private val nowMs: () -> Long,
) {
    var stage: PretestStage by mutableStateOf(PretestStage.Choosing)
        private set
    var error: String? by mutableStateOf(null)
        private set

    /** The option chosen for each question of the round, and how many were answered (not skipped). */
    var chosen: Map<Int, String> by mutableStateOf(emptyMap())
        private set
    var answered: Set<Int> by mutableStateOf(emptySet())
        private set
    private var shownAt = nowMs()

    suspend fun start(count: Int?) {
        val number = count ?: return run { error = "Use um número de 1 a 20." }
        when (val result = core.pretest.start(PretestStartInput(workspaceId, materialId, number))) {
            is Result.Fail -> error = result.error.fields?.firstOrNull()?.message ?: result.error.message

            is Result.Ok -> {
                error = null
                chosen = emptyMap()
                answered = emptySet()
                stage = PretestStage.Answering(result.data.roundId, result.data.questions, 0)
                shownAt = nowMs()
                interact(result.data.questions.firstOrNull())
            }
        }
    }

    fun choose(questionId: Int, key: String) {
        if (questionId !in answered) chosen = chosen + (questionId to key)
    }

    /** Sends the chosen option of the question shown and goes on. */
    suspend fun answer() {
        val round = stage as? PretestStage.Answering ?: return
        val question = round.questions[round.position]
        val key = chosen[question.id] ?: return
        val seconds = round((nowMs() - shownAt) / MS_PER_SECOND * ROUND_TO) / ROUND_TO
        val input = PretestAnswerInput(workspaceId, round.round, question.id, key, seconds)
        when (val result = core.pretest.answer(input)) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                error = null
                answered = answered + question.id
                forward()
            }
        }
    }

    /** To the next question; past the last one the round is over and the summary comes. */
    suspend fun forward() {
        val round = stage as? PretestStage.Answering ?: return
        if (round.position < round.questions.size - 1) {
            stage = round.copy(position = round.position + 1)
            shownAt = nowMs()
            interact(round.questions[round.position + 1])
        } else {
            finish()
        }
    }

    fun previous() {
        val round = stage as? PretestStage.Answering ?: return
        if (round.position > 0) stage = round.copy(position = round.position - 1)
    }

    /** Ends the round and shows the score and the correction, when something was answered. */
    suspend fun finish() {
        val round = stage as? PretestStage.Answering ?: return
        if (answered.isEmpty()) {
            stage = PretestStage.Choosing
            return
        }
        showSummary(round.round)
    }

    suspend fun showSummary(roundId: String) {
        when (val result = core.pretest.summary(PretestSummaryInput(workspaceId, roundId))) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                error = null
                stage = PretestStage.Summary(result.data)
            }
        }
    }

    suspend fun history() {
        when (val result = core.pretest.history(PretestHistoryInput(workspaceId, materialId))) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                error = null
                stage = PretestStage.History(result.data.rounds)
            }
        }
    }

    fun again() {
        error = null
        stage = PretestStage.Choosing
    }

    private suspend fun interact(question: QuestionView?) {
        core.time.activity(TimeActivityInput(workspaceId, ActivitySource.PRACTICE, itemId = question?.id))
    }
}
