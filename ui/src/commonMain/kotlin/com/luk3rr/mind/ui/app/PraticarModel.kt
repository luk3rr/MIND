/*
 * Filename: PraticarModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ActivitySource
import com.luk3rr.mind.core.contract.Feedback
import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.contract.MakeCardInput
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PracticeCounts
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.PracticeNextInput
import com.luk3rr.mind.core.contract.PracticeQuestionInfo
import com.luk3rr.mind.core.contract.PracticeSaveSettingsInput
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.core.contract.ReleaseBlockInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.contract.TimeActivityInput
import com.luk3rr.mind.core.contract.TimeLeaveInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlin.math.round

/** The answer given to a question; its feedback may still be waiting for the end of the block. */
data class Given(val answer: String, val attemptId: Int, val releaseAt: String?)

/** A question of the session with what the person did on it, so they can leave it and come back. */
data class DeckEntry(
    val question: PracticeQuestionInfo,
    /** The group of the question in a mixed queue, so the rotation continues from it. */
    val mixKey: String?,
    val chosen: String? = null,
    val confidence: Int? = null,
    val given: Given? = null,
    val feedback: Feedback? = null,
    /** What happened when the person asked for the card of a mistake; shown under the correction. */
    val cardMessage: String? = null,
)

/** The entry with the texts and pictures the item has now; what the person answered stays. */
private fun DeckEntry.edited(item: ReviewItem): DeckEntry {
    val texts = item.options.associate { it.key to it.text }
    val shown = question.item.copy(
        statement = item.front,
        options = question.item.options.map { it.copy(text = texts[it.key] ?: it.text) },
        images = item.images.takeIf { it.isNotEmpty() },
    )
    return copy(
        question = question.copy(item = shown),
        feedback = feedback?.copy(
            statement = item.front,
            explanation = item.back,
            options = item.options,
            images = item.images.takeIf { it.isNotEmpty() },
        ),
    )
}

private const val CARD_MADE = "Card criado. Ele já está na fila de estudo."
private const val CARD_EXISTS = "Este erro já virou um card."
private const val MS_PER_SECOND = 1000.0
private const val ROUND_TO = 10.0

/**
 * A practice session: a list of the questions already shown. Skipping moves on without answering, going back returns to
 * one (answered or not) and the skipped ones can be picked up again at the end. Feedback that waits for the end of the
 * block is released at the end of the queue or when the person asks.
 */
@Suppress("TooManyFunctions") // one small function per thing the person can do in the session
class PraticarModel(
    private val core: CoreApi,
    private val workspaceId: Int,
    private val nowMs: () -> Long,
    private val filters: FilterStore = FilterStore(),
) {
    var deck: List<DeckEntry> by mutableStateOf(emptyList())
        private set

    /** `index == deck.size` is the end of the queue. */
    var index by mutableIntStateOf(0)
        private set
    var counts: PracticeCounts? by mutableStateOf(null)
        private set
    var settings: PracticeSettingsInfo? by mutableStateOf(null)
        private set
    var redo by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    var exhausted by mutableStateOf(false)
        private set
    var error: String? by mutableStateOf(null)
        private set

    /** What the questions are restricted to; empty means every question. */
    var filter: StudyFilter by mutableStateOf(StudyFilter())
        private set

    /** The topics, materials and types of the workspace with how many questions each holds. */
    var facets: StudyFacets? by mutableStateOf(null)
        private set
    var mixChoice: MixChoice by mutableStateOf(MixChoice.SETTING)
        private set

    /** The feedback of the block, once released: it replaces the questions on the screen. */
    var block: List<Feedback>? by mutableStateOf(null)
        private set

    /** The person tried to answer without saying how sure they are, and the workspace asks for it. */
    var needsConfidence by mutableStateOf(false)
        private set
    private var shownAt = nowMs()

    /** Editing and discarding the question on the screen. */
    val fix = ItemFix(core, workspaceId)

    val entry: DeckEntry? get() = deck.getOrNull(index)

    val askConfidence: Boolean get() = settings?.confidence == true

    /** Answers given in this session whose feedback still waits for the end of the block. */
    val waiting: List<DeckEntry> get() = deck.filter {
        it.given != null && it.feedback == null &&
            it.given.releaseAt == null
    }

    val skipped: Int get() = deck.count { it.given == null }

    suspend fun start() {
        core.practice.releaseAbandoned(WorkspaceOnlyInput(workspaceId))
        reloadSettings()
        facets = (core.practice.facets(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.data
        facets?.let { filter = filters.load().within(it) }
        restart()
    }

    /** An item was written from this screen: the counts follow, and a session with nothing left takes it in. */
    suspend fun itemAdded() {
        facets = (core.practice.facets(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.data ?: facets
        if (loaded && entry == null && block == null) restart()
        refreshCounts()
    }

    suspend fun setFilter(next: StudyFilter) {
        if (next == filter) return
        filter = next
        filters.save(next)
        restart()
    }

    suspend fun setMix(choice: MixChoice) {
        if (choice == mixChoice) return
        mixChoice = choice
        restart()
    }

    /** Saves the three practices; the message names what is wrong, `null` when all was saved. */
    suspend fun saveSettings(feedback: FeedbackMode, confidence: Boolean, interleave: Boolean): String? {
        val input = PracticeSaveSettingsInput(workspaceId, feedback, confidence, interleave)
        return when (val result = core.practice.saveSettings(input)) {
            is Result.Ok -> null.also { reloadSettings() }
            is Result.Fail -> result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
        }
    }

    suspend fun reloadSettings() {
        settings = (core.practice.settings(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.data?.settings
    }

    /** A new option (redo, settings) starts the session over. */
    suspend fun restart() {
        deck = emptyList()
        index = 0
        exhausted = false
        loaded = false
        block = null
        fetch(emptyList(), 0)
    }

    suspend fun toggleRedo() {
        redo = !redo
        restart()
    }

    private suspend fun fetch(shown: List<DeckEntry>, from: Int) {
        val mix = mixOf(mixChoice, filter, settings?.interleave == true)
            ?.let { MixRequest(it, shown.lastOrNull()?.mixKey) }
        val input =
            PracticeNextInput(
                workspaceId,
                filter = filter.takeIf { it != StudyFilter() },
                redo = redo.takeIf { it },
                exclude = shown.map { it.question.item.id }.takeIf { it.isNotEmpty() },
                mix = mix,
            )
        when (val result = core.practice.next(input)) {
            is Result.Fail -> {
                error = result.error.message
                loaded = true
            }

            is Result.Ok -> {
                error = null
                loaded = true
                counts = result.data.counts
                val question = result.data.question
                if (question == null) {
                    exhausted = true
                    index = shown.size
                } else {
                    deck = shown + DeckEntry(question, result.data.mixKey)
                    index = from
                    shownAt = nowMs()
                    interact(question.item.id)
                }
            }
        }
    }

    fun choose(key: String) {
        val current = entry ?: return
        if (current.given == null) update(index) { it.copy(chosen = key) }
    }

    fun setConfidence(level: Int) {
        needsConfidence = false
        update(index) { it.copy(confidence = level) }
    }

    /** Sends the chosen option; with the confidence missing, only asks for it. */
    suspend fun submit() {
        val current = entry ?: return
        val answer = current.chosen ?: return
        if (current.given != null) return
        if (askConfidence && current.confidence == null) {
            needsConfidence = true
            return
        }
        val seconds = round((nowMs() - shownAt) / MS_PER_SECOND * ROUND_TO) / ROUND_TO
        val at = index
        val input =
            PracticeAnswerInput(
                workspaceId,
                current.question.item.id,
                answer,
                seconds,
                current.confidence.takeIf { askConfidence },
            )
        when (val result = core.practice.answer(input)) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                error = null
                update(at) {
                    it.copy(
                        given = Given(answer, result.data.attemptId, result.data.releaseAt),
                        feedback = result.data.feedback,
                    )
                }
                interact(current.question.item.id)
                refreshCounts()
            }
        }
    }

    /** The counts of the screen after an answer, so "hoje" and "para refazer" follow what was done. */
    private suspend fun refreshCounts() {
        counts = (core.practice.counts(PracticeCountsInput(workspaceId, filter)) as? Result.Ok)?.data ?: counts
    }

    /** Makes the card that revisits a missed question, once. */
    suspend fun makeCard() {
        val current = entry ?: return
        val at = index
        val message =
            when (val result = core.notebook.makeCard(MakeCardInput(workspaceId, current.question.item.id))) {
                is Result.Fail -> result.error.message
                is Result.Ok -> if (result.data.created) CARD_MADE else CARD_EXISTS
            }
        update(at) { it.copy(cardMessage = message) }
    }

    /** Shows the saved text of a question that was edited, in the question and in its correction. */
    fun showEdited(item: ReviewItem) {
        deck = deck.map { if (it.question.item.id == item.id) it.edited(item) else it }
    }

    /** Takes a discarded question out of the session and goes on with the one that takes its place. */
    suspend fun drop(itemId: Int) {
        val rest = deck.filterNot { it.question.item.id == itemId }
        deck = rest
        refreshCounts()
        when {
            index < rest.size -> show(index)
            exhausted -> index = rest.size
            else -> fetch(rest, rest.size)
        }
        releaseAtTheEnd()
    }

    /** Practice only the questions answered wrongly, as the notebook asks; starts over when already loaded. */
    suspend fun enableRedo() {
        if (redo) return
        redo = true
        if (loaded) restart()
    }

    /** To the next question of the session, asking for a new one when there is none ahead. */
    suspend fun forward() {
        when {
            index < deck.size - 1 -> show(index + 1)
            exhausted -> index = deck.size
            else -> fetch(deck, deck.size)
        }
        releaseAtTheEnd()
    }

    fun previous() {
        if (index > 0) show(index - 1)
    }

    /** Goes back to the first question that was skipped, when there is one. */
    fun backToSkipped() {
        val first = deck.indexOfFirst { it.given == null }
        if (first >= 0) show(first)
    }

    /** Releases the feedback of the waiting answers and shows it, ending the block. */
    suspend fun releaseBlock() {
        val ids = waiting.mapNotNull { it.given?.attemptId }
        if (ids.isEmpty()) return
        when (val result = core.practice.releaseBlock(ReleaseBlockInput(workspaceId, ids))) {
            is Result.Fail -> error = result.error.message

            is Result.Ok -> {
                val byAttempt = result.data.entries.associateBy { it.attemptId }
                deck = deck.map {
                    if (it.given != null && it.feedback == null && it.given.releaseAt == null) {
                        it.copy(feedback = byAttempt[it.given.attemptId])
                    } else {
                        it
                    }
                }
                block = result.data.entries
            }
        }
    }

    /** Leaves the feedback of the block and goes on with a new one. */
    suspend fun newBlock() {
        block = null
        if (exhausted) restart()
    }

    /** At the end of the queue the waiting feedback is released by itself. */
    private suspend fun releaseAtTheEnd() {
        val atTheEnd = loaded && exhausted && index >= deck.size
        if (atTheEnd && waiting.isNotEmpty() && block == null) releaseBlock()
    }

    private fun show(position: Int) {
        index = position
        shownAt = nowMs()
    }

    private fun update(position: Int, change: (DeckEntry) -> DeckEntry) {
        deck = deck.mapIndexed { at, entry -> if (at == position) change(entry) else entry }
    }

    /** A sign of the person on the screen counts while a question is on it. */
    suspend fun touched() {
        val question = entry?.question.takeIf { loaded && block == null }
        if (question != null) interact(question.item.id)
    }

    suspend fun leave() {
        core.time.leave(TimeLeaveInput(workspaceId, ActivitySource.PRACTICE))
    }

    /** Every interaction counts as study time of the practice while the automatic counting is on. */
    private suspend fun interact(itemId: Int) {
        core.time.activity(TimeActivityInput(workspaceId, ActivitySource.PRACTICE, itemId = itemId))
    }
}
