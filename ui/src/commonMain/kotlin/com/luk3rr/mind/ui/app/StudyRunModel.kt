/*
 * Filename: StudyRunModel.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.clock.instantOf
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyCounts
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeLeaveInput
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.contract.Waiting
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.study.Rating

/** What the Study screen shows now. */
sealed interface StudyState {
    data object Loading : StudyState

    /** A card with its question side; the answer is hidden until the person asks. */
    data class Question(val card: CardView) : StudyState

    data class Answer(val card: CardView) : StudyState

    /** The queue is empty: the session is over when something was studied, otherwise there was nothing to study. */
    data class Empty(val waiting: Waiting?, val studied: Int, val minutes: Int) : StudyState

    data class Failed(val message: String) : StudyState
}

private const val MS_PER_MINUTE = 60_000L
private const val MAX_DURATION_MS = 86_400_000L

/**
 * A study session: the next card, showing the answer, giving a rating (saved at once), taking it back, and asking for
 * more than the queue of the day. A failure while saving keeps the card on the screen so the rating can be sent again.
 */
@Suppress("TooManyFunctions") // one function per thing the person does on the screen
class StudyRunModel(
    private val core: CoreApi,
    private val workspaceId: Int,
    private val nowMs: () -> Long,
    filters: FilterStore = FilterStore(),
) {
    /** What is studied: the filter, the mix and what was asked beyond the queue of the day. */
    val queue = StudyQueue(core, workspaceId, filters)

    var state: StudyState by mutableStateOf(StudyState.Loading)
        private set
    var counts: StudyCounts? by mutableStateOf(null)
        private set

    /** The message of the last rating that could not be saved; the card stays and the same rating can be retried. */
    var saveError: String? by mutableStateOf(null)
        private set
    var rated by mutableIntStateOf(0)
        private set

    /** Counts the cards put on the screen, so that the screen knows another one has taken the place of the last. */
    var turn by mutableIntStateOf(0)
        private set
    private var shownAt = nowMs()
    private val startedAt = nowMs()
    private var pending: Rating? = null

    /** Editing and discarding the card on the screen. */
    val fix = ItemFix(core, workspaceId)

    /** Entering the screen: the choices of the filter are brought up to date and a first card is asked for. */
    suspend fun open() {
        val reset = queue.load()
        if (reset || state == StudyState.Loading || state is StudyState.Empty) next()
    }

    /** Changes what is studied and asks the queue again. */
    suspend fun change(edit: StudyQueue.() -> Unit) {
        queue.edit()
        next()
    }

    /** The next card of the queue; with [keep], that card again, as after it is edited. */
    suspend fun next(keep: Int? = null) {
        when (val result = core.study.next(queue.input(keep))) {
            is Result.Fail -> state = StudyState.Failed(result.error.message)

            is Result.Ok -> {
                counts = result.data.counts
                val card = result.data.card
                if (keep == null) {
                    queue.shown(result.data.mixKey)
                    turn += 1
                }
                shownAt = nowMs()
                state =
                    if (card != null) {
                        StudyState.Question(card)
                    } else {
                        StudyState.Empty(result.data.waiting, rated, ((nowMs() - startedAt) / MS_PER_MINUTE).toInt())
                    }
            }
        }
    }

    /** The person asked to see the answer. */
    suspend fun reveal() {
        val question = state as? StudyState.Question ?: return
        state = StudyState.Answer(question.card)
        interact(question.card)
    }

    suspend fun rate(rating: Rating) {
        val answer = state as? StudyState.Answer ?: return
        pending = rating
        val duration = (nowMs() - shownAt).coerceIn(0, MAX_DURATION_MS).toInt()
        when (val result = core.study.rate(StudyRateInput(workspaceId, answer.card.itemId, rating.value, duration))) {
            is Result.Fail -> saveError = result.error.message

            is Result.Ok -> {
                saveError = null
                pending = null
                rated += 1
                interact(answer.card)
                next()
            }
        }
    }

    /** Sends again the rating that failed. */
    suspend fun retry() {
        pending?.let { rate(it) }
    }

    /** Takes back the last rating and shows that card again. */
    suspend fun undo() {
        val undone = (core.study.undo(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.data?.itemId ?: return
        rated = maxOf(rated - 1, 0)
        saveError = null
        when (val result = core.study.next(queue.input(undone))) {
            is Result.Ok -> {
                counts = result.data.counts
                result.data.card?.let {
                    shownAt = nowMs()
                    turn += 1
                    state = StudyState.Question(it)
                }
            }

            is Result.Fail -> state = StudyState.Failed(result.error.message)
        }
    }

    /** How long until a card that is waiting comes back. */
    fun millisUntil(isoUtc: String): Long = instantOf(isoUtc) - nowMs()

    suspend fun settings(): TodayStudy? = (core.study.today(StudyTodayInput(workspaceId)) as? Result.Ok)?.data

    /** Saves the settings; the message names what is wrong when something is refused, `null` when all was saved. */
    suspend fun saveSettings(form: StudyForm): String? =
        when (val result = core.study.saveSettings(form.toInput(workspaceId))) {
            is Result.Ok -> null
            is Result.Fail -> result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
        }

    /** A sign of the person on the screen counts while a card is on it. */
    suspend fun touched() {
        val card = (state as? StudyState.Question)?.card ?: (state as? StudyState.Answer)?.card
        if (card != null) interact(card)
    }

    suspend fun leave() {
        core.time.leave(TimeLeaveInput(workspaceId, ActivitySource.CARDS))
    }

    /** Every interaction counts as study time while the automatic counting is on. */
    private suspend fun interact(card: CardView) {
        core.time.activity(TimeActivityInput(workspaceId, ActivitySource.CARDS, itemId = card.itemId))
    }
}
