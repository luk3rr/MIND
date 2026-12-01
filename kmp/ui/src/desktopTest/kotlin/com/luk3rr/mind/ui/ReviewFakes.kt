/*
 * Filename: ReviewFakes.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.ReviewApi
import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.BulkInput
import com.luk3rr.mind.core.contract.BulkResult
import com.luk3rr.mind.core.contract.DiscardedFlag
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ItemStatus
import com.luk3rr.mind.core.contract.RestoredStatus
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewCounts
import com.luk3rr.mind.core.contract.ReviewDetail
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.ReviewIdsInput
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewItemInput
import com.luk3rr.mind.core.contract.ReviewList
import com.luk3rr.mind.core.contract.ReviewListInput
import com.luk3rr.mind.core.contract.ReviewResult
import com.luk3rr.mind.core.contract.ReviewRunInput
import com.luk3rr.mind.core.contract.RunList
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail

internal fun run(id: Int, kind: String = "card", subtype: String = "qa", status: String = "done") = RunView(
    id, kind, subtype, 1, 1, 8, null, "modelo", 10, 8, 0, 0, 0, 0, 0, 1, true, 0, 0, 0, 0.0, status, emptyList(),
    null, null, null, "2026-03-10T15:00:00.000Z", "2026-03-10T15:05:00.000Z", null, 0,
)

@Suppress("LongParameterList")
internal fun reviewItem(
    id: Int,
    front: String,
    back: String,
    runId: Int = 1,
    status: String = "draft",
    kind: String = "card",
    subtype: String = "qa",
    options: List<FeedbackOption> = emptyList(),
    answer: String? = null,
    topic: String? = null,
    chunkId: Int? = 10,
) = ReviewItem(
    id, runId, kind, subtype, front, back, status, topic, "Biologia celular", 3, "a célula é a unidade da vida",
    chunkId,
    null, false, "generated", "2026-03-10T15:00:00.000Z", null, options, answer,
)

internal val OPTIONS = listOf(
    FeedbackOption("A", "Mitocôndria", "Produz a energia da célula."),
    FeedbackOption("B", "Ribossomo", "Faz proteínas, não energia."),
    FeedbackOption("C", "Lisossomo", "Digere materiais."),
)

/** A review that answers from lists and remembers what it was asked; changes show up in the next answer. */
@Suppress("TooManyFunctions")
class ScriptedReview(
    val runs: MutableList<RunView> = mutableListOf(),
    val items: MutableList<ReviewItem> = mutableListOf(),
    private val sourceText: String = "A célula é a unidade básica da vida. A mitocôndria produz energia.",
) : ReviewApi {
    val calls = mutableListOf<String>()

    private fun counts(runId: Int) = ReviewCounts(
        items.count { it.runId == runId && it.status == "draft" },
        items.count { it.runId == runId && it.status == "approved" },
        items.count { it.runId == runId && it.status == "discarded" },
    )

    private fun view(runId: Int): RunView = runs.first { it.id == runId }.let { it.copy(pending = counts(runId).draft) }

    private fun setStatus(id: Int, status: String) {
        val index = items.indexOfFirst { it.id == id }
        items[index] = items[index].copy(status = status)
    }

    override suspend fun generations(input: WorkspaceOnlyInput) =
        Result.Ok(RunList(runs.map { view(it.id) }.sortedByDescending { it.id }))

    override suspend fun list(input: ReviewListInput): Result<ReviewList> {
        val wanted = input.status?.name?.lowercase()
        return Result.Ok(
            ReviewList(
                view(input.runId),
                items.filter { it.runId == input.runId && (wanted == null || it.status == wanted) },
                counts(input.runId),
            ),
        )
    }

    override suspend fun get(input: ReviewItemInput): Result<ReviewDetail> =
        Result.Ok(ReviewDetail(items.first { it.id == input.itemId }, sourceText))

    private fun decide(ids: List<Int>, to: String): Result<ReviewResult> {
        calls += "$to:${ids.joinToString(",")}"
        val drafts = ids.distinct().filter { id -> items.any { it.id == id && it.status == "draft" } }
        drafts.forEach { setStatus(it, to) }
        val skipped = ids.distinct().size - drafts.size
        return Result.Ok(
            if (to == "approved") ReviewResult(drafts.size, 0, skipped) else ReviewResult(0, drafts.size, skipped),
        )
    }

    override suspend fun approve(input: ReviewIdsInput) = decide(input.ids, "approved")

    override suspend fun discard(input: ReviewIdsInput) = decide(input.ids, "discarded")

    override suspend fun approveAll(input: ReviewRunInput): Result<ReviewResult> {
        calls += "approveAll:${input.runId}"
        return decide(items.filter { it.runId == input.runId && it.status == "draft" }.map { it.id }, "approved")
    }

    override suspend fun edit(input: ReviewEditInput): Result<ReviewItem> {
        calls += "edit:${input.itemId}:${input.front}:${input.back}:${input.topic}:${input.answer}"
        if (input.front.isBlank()) return fail(ErrorCode.VALIDATION_ERROR, "A frente do card não pode ficar vazia.")
        val index = items.indexOfFirst { it.id == input.itemId }
        items[index] = items[index].copy(
            front = input.front,
            back = input.back,
            topic = input.topic,
            edited = true,
            options = input.options ?: items[index].options,
            answer = input.answer ?: items[index].answer,
            images = (input.images as? kotlinx.serialization.json.JsonObject) ?: items[index].images,
        )
        return Result.Ok(items[index])
    }

    override suspend fun discardApproved(input: ReviewItemInput): Result<DiscardedFlag> {
        calls += "discardApproved:${input.itemId}"
        setStatus(input.itemId, "discarded")
        return Result.Ok(DiscardedFlag(true))
    }

    override suspend fun restore(input: ReviewItemInput): Result<RestoredStatus> {
        calls += "restore:${input.itemId}"
        setStatus(input.itemId, "draft")
        return Result.Ok(RestoredStatus(ItemStatus.DRAFT))
    }

    override suspend fun bulk(input: BulkInput): Result<BulkResult> {
        calls += "bulk:${input.action.name.lowercase()}:${input.ids.joinToString(",")}:${input.topic}"
        input.ids.forEach { id ->
            val index = items.indexOfFirst { it.id == id }
            items[index] = when (input.action) {
                BulkAction.TOPIC -> items[index].copy(topic = input.topic)
                BulkAction.DISCARD -> items[index].copy(status = "discarded")
                BulkAction.RESTORE -> items[index].copy(status = "draft")
                BulkAction.APPROVE -> items[index].copy(status = "approved")
            }
        }
        return Result.Ok(BulkResult(input.ids.size, 0))
    }
}

internal fun review() = ScriptedReview(
    runs = mutableListOf(run(1), run(2, "question", "multiple_choice"), run(3, status = "partial")),
    items = mutableListOf(
        reviewItem(1, "O que é uma célula?", "A unidade básica da vida."),
        reviewItem(2, "Onde nasce a energia?", "Na mitocôndria.", topic = "Biologia"),
        reviewItem(3, "A {{c1::mitocôndria}} produz energia.", "", subtype = "cloze"),
        reviewItem(4, "Já aprovado.", "Sim.", status = "approved"),
        reviewItem(5, "Já descartado.", "Sim.", status = "discarded"),
        reviewItem(
            6,
            "Qual organela produz energia?",
            "A mitocôndria faz a respiração celular.",
            runId = 2,
            kind = "question",
            subtype = "multiple_choice",
            options = OPTIONS,
            answer = "A",
        ),
    ),
)
