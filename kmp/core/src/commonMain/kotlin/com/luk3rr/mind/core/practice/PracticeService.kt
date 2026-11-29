/*
 * Filename: practice/PracticeService.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.practice

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Feedback
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.contract.OpenFeedbackOutput
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PracticeAnswerOutput
import com.luk3rr.mind.core.contract.PracticeCounts
import com.luk3rr.mind.core.contract.PracticeNextOutput
import com.luk3rr.mind.core.contract.PracticeQuestionInfo
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.NewAttempt
import com.luk3rr.mind.core.store.QueueRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.study.mixKeyOf
import com.luk3rr.mind.core.study.pick
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val NOT_APPROVED = "Só questões aprovadas podem ser respondidas."
private const val PICK_OPTION = "Escolha uma das alternativas."
private const val ASK_CONFIDENCE = "Informe o quanto você está seguro."
private const val CONFIDENCE_HELP = "Escolha chute, acho que sei ou tenho certeza."
private const val DEFAULT_LIMIT = 200

private fun notAQuestion(itemId: Int) = fail(ErrorCode.ITEM_NOT_FOUND, "Não existe questão com id $itemId.")

/** A question picked for the queue, with the group it came from when the queue is mixed. */
private class Picked(val row: QueueRow, val mixKey: String?)

/** Answering approved questions, with a queue of unseen and wrongly answered ones. */
internal class PracticeService(private val clock: Clock, private val tz: TzOffset) {
    /**
     * Never-answered questions first, then those answered wrongly last time (oldest first). With `redo`, questions
     * answered correctly last time follow (oldest first). A mixed queue keeps the parts in order and rotates the groups
     * inside each of them.
     */
    private suspend fun queue(
        store: WorkspaceStore,
        limit: Int,
        filter: CardFilter,
        redo: Boolean,
        exclude: Set<Int>,
        mix: MixRequest?,
    ): List<Picked> {
        val history = store.attemptHistory()
        val unseen = mutableListOf<QueueRow>()
        val wrong = mutableListOf<Pair<Long, QueueRow>>()
        val right = mutableListOf<Pair<Long, QueueRow>>()
        for (row in store.practiceQuestions(filter)) {
            if (row.itemId in exclude) continue
            val seen = history[row.itemId]
            when {
                seen == null -> unseen += row
                !seen.lastCorrect -> wrong += seen.lastId to row
                redo -> right += seen.lastId to row
            }
        }
        val parts =
            listOf(
                unseen,
                wrong.sortedBy { it.first }.map { it.second },
                right.sortedBy { it.first }.map { it.second },
            )
        if (mix == null) return parts.flatten().take(limit).map { Picked(it, null) }
        val keyed = { row: QueueRow -> mixKeyOf(mix.by, row.topicId, row.materialId) }
        val chosen = mutableListOf<Picked>()
        var lastKey = mix.afterKey
        for (part in parts) {
            val pool = part.toMutableList()
            while (chosen.size < limit && pool.isNotEmpty()) {
                val next = checkNotNull(pick(pool, keyed, lastKey))
                pool.remove(next)
                lastKey = keyed(next)
                chosen += Picked(next, lastKey)
            }
        }
        return chosen
    }

    suspend fun next(
        store: WorkspaceStore,
        filter: CardFilter,
        redo: Boolean,
        exclude: Set<Int>,
        mix: MixRequest?,
    ): Result<PracticeNextOutput> {
        val first = queue(store, 1, filter, redo, exclude, mix).firstOrNull()
        val counts = counts(store, filter)
        if (first == null) return Result.Ok(PracticeNextOutput(null, counts, null))
        val detail =
            store.itemDetail(first.row.itemId) ?: return notAQuestion(first.row.itemId)
        val history = store.attemptHistory()[first.row.itemId]
        val info = PracticeQuestionInfo(
            item = QuestionViews.view(QuestionViews.info(detail)),
            attempts = history?.attempts ?: 0,
            lastCorrect = history?.lastCorrect,
        )
        return Result.Ok(PracticeNextOutput(info, counts, first.mixKey))
    }

    suspend fun counts(store: WorkspaceStore, filter: CardFilter): PracticeCounts {
        val ids = store.practiceQuestions(filter).map { it.itemId }
        val history = store.attemptHistory()
        val today = store.attemptsOn(StudyDay.of(clock(), tz))
        val unseen = ids.count { it !in history }
        val retry = ids.count { history[it]?.lastCorrect == false }
        return PracticeCounts(unseen, retry, today.answered, today.correct, unseen + retry)
    }

    /** Saves an answer; the feedback comes back only when it is already visible (immediate mode). */
    suspend fun answer(store: WritableWorkspaceStore, input: PracticeAnswerInput): Result<PracticeAnswerOutput> {
        val moment = clock()
        val detail = store.itemDetail(input.itemId)
        if (detail == null || detail.kind != "question") return notAQuestion(input.itemId)
        if (detail.status != "approved") return fail(ErrorCode.VALIDATION_ERROR, NOT_APPROVED)
        val payload = payloadOf(detail.payloadJson)
        val keys = optionKeys(payload)
        if (input.answer !in keys) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                PICK_OPTION,
                listOf(FieldError("answer", "Use uma destas: ${keys.joinToString(", ")}.")),
            )
        }
        val settings = PracticeSettingsRules.read(store)
        if (input.confidence == null && settings.confidence) {
            return fail(
                ErrorCode.VALIDATION_ERROR,
                ASK_CONFIDENCE,
                listOf(FieldError("confidence", CONFIDENCE_HELP)),
            )
        }
        val release = releaseFor(settings.feedback, moment, tz)
        val id =
            store.write {
                insertAttempt(
                    NewAttempt(
                        itemId = input.itemId,
                        answer = input.answer,
                        correct = input.answer == payload["answer"]?.contentText(),
                        seconds = input.seconds,
                        answeredAt = Iso.format(moment),
                        day = StudyDay.of(moment, tz),
                        confidence = input.confidence,
                        releaseAt = release.releaseAt,
                        seenAt = if (release.seen) release.releaseAt else null,
                    ),
                ).toInt()
            }
        val feedback = if (release.seen) {
            feedback(store, listOf(id)).let {
                (it as? Result.Ok)?.data?.firstOrNull()
            }
        } else {
            null
        }
        return Result.Ok(PracticeAnswerOutput(id, feedback, release.releaseAt))
    }

    /** The feedback of the given answers, in the order asked; an unknown answer is refused. */
    suspend fun feedback(store: WorkspaceStore, ids: List<Int>): Result<List<Feedback>> {
        val rows = store.attempts(ids).associateBy { it.id }
        val entries = mutableListOf<Feedback>()
        for (id in ids) {
            val row =
                rows[id]
                    ?: return fail(
                        ErrorCode.VALIDATION_ERROR,
                        "Resposta não encontrada.",
                        listOf(FieldError("attemptIds", "Não existe resposta com id $id.")),
                    )
            val detail = store.itemDetail(row.itemId) ?: return fail(
                ErrorCode.ITEM_NOT_FOUND,
                "Não existe item com id ${row.itemId}.",
            )
            entries += QuestionViews.feedback(QuestionViews.info(detail), row)
        }
        return Result.Ok(entries)
    }

    /** How many answers have feedback ready that the student has not seen. */
    suspend fun pendingCount(store: WorkspaceStore): Int = store.pendingFeedbackCount(Iso.format(clock()))

    /** The feedback that is ready and not seen yet, oldest answer first; what is returned is marked as seen. */
    suspend fun openFeedback(store: WritableWorkspaceStore, limit: Int?): Result<OpenFeedbackOutput> {
        val now = Iso.format(clock())
        val ids = store.pendingAttemptIds(now, limit ?: DEFAULT_LIMIT)
        val entries =
            if (ids.isEmpty()) {
                emptyList()
            } else {
                when (val found = feedback(store, ids)) {
                    is Result.Fail -> return found
                    is Result.Ok -> found.data
                }
            }
        if (ids.isNotEmpty()) store.write { markSeenNow(ids, now) }
        return Result.Ok(OpenFeedbackOutput(entries, pendingCount(store)))
    }

    /** Releases the feedback of a block: the answers that were waiting become visible and are marked as seen. */
    suspend fun releaseBlock(store: WritableWorkspaceStore, ids: List<Int>): Result<List<Feedback>> {
        val entries =
            when (val found = feedback(store, ids)) {
                is Result.Fail -> return found
                is Result.Ok -> found.data
            }
        val moment = Iso.format(clock())
        store.write {
            releaseAttempts(ids, moment)
            markSeen(ids, moment)
        }
        return Result.Ok(entries)
    }

    /** Releases the feedback of answers whose block was left unfinished; returns how many were released. */
    suspend fun releaseAbandoned(store: WritableWorkspaceStore): Int {
        val moment = Iso.format(clock())
        return store.write { releaseAbandoned(moment) }
    }
}

private fun payloadOf(json: String): JsonObject = try {
    Json.parseToJsonElement(json).jsonObject
} catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
    JsonObject(emptyMap())
}

private fun optionKeys(payload: JsonObject): List<String> =
    (payload["options"] as? JsonArray).orEmpty().mapNotNull { entry ->
        (entry as? JsonObject)?.get("key")?.contentText()
    }

private fun JsonElement.contentText(): String? = runCatching { jsonPrimitive.contentOrNull }.getOrNull() ?: toString()
