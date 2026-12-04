/*
 * Filename: review/ReviewService.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.review

import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.BulkResult
import com.luk3rr.mind.core.contract.DiscardNote
import com.luk3rr.mind.core.contract.DiscardedFlag
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.ItemStatus
import com.luk3rr.mind.core.contract.PdfSource
import com.luk3rr.mind.core.contract.RestoredStatus
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewCounts
import com.luk3rr.mind.core.contract.ReviewDetail
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewList
import com.luk3rr.mind.core.contract.ReviewListInput
import com.luk3rr.mind.core.contract.ReviewResult
import com.luk3rr.mind.core.contract.RunList
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.images.cleanImages
import com.luk3rr.mind.core.images.hashesOf
import com.luk3rr.mind.core.store.ReviewRow
import com.luk3rr.mind.core.store.ReviewWriter
import com.luk3rr.mind.core.store.RunRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.topics.cleanTopic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private const val LIST_LIMIT = 200
private const val ALL_DRAFTS = 10_000
private const val RUNS_LISTED = 500
private const val IMAGE_GONE = "A imagem não foi encontrada. Anexe-a de novo."
private val ACTIVE_RUN = setOf("queued", "running")

internal fun runViewOf(row: RunRow): RunView = RunView(
    id = row.id,
    kind = row.kind,
    subtype = row.subtype,
    materialId = row.materialId,
    pageFrom = row.pageFrom,
    pageTo = row.pageTo,
    topicId = row.topicId,
    model = row.model,
    requested = row.requested,
    generated = row.generated,
    discardedNoSource = row.discardedNoSource,
    discardedInvalid = row.discardedInvalid,
    discardedDuplicate = row.discardedDuplicate,
    discardedUnsupported = row.discardedUnsupported,
    discardedOutOfScope = row.discardedOutOfScope,
    rounds = row.rounds,
    withAnalysis = row.withAnalysis,
    approved = row.approved,
    approvedUnedited = row.approvedUnedited,
    discardedReview = row.discardedReview,
    costUsd = row.costUsd,
    status = row.status,
    discardLog = Json.parseToJsonElement(row.discardLog).jsonArray.map {
        DiscardNote(it.jsonObject.text("reason"), it.jsonObject.text("front"))
    },
    errorCode = row.errorCode,
    errorDetail = row.errorDetail,
    jobId = row.jobId,
    createdAt = row.createdAt,
    finishedAt = row.finishedAt,
    progress = if (row.status in ACTIVE_RUN && row.jobId != null) row.jobProgress else null,
    pending = row.pending,
)

private fun itemOf(row: ReviewRow): ReviewItem {
    val payload = parse(row.payloadJson)
    val question = row.kind == "question"
    val options = (payload["options"] as? JsonArray).orEmpty().map {
        FeedbackOption(it.jsonObject.text("key"), it.jsonObject.text("text"), it.jsonObject.text("why"))
    }
    val pdf = if (row.chunkId != null && row.sourcePage != null) row.pdfMaterialId else null
    return ReviewItem(
        id = row.id,
        runId = row.runId,
        kind = row.kind,
        subtype = row.subtype,
        front = payload.text(if (question) "statement" else "front"),
        back = payload.text(if (question) "explanation" else "back"),
        status = row.status,
        topic = row.topicName,
        sourceTitle = row.sourceTitle,
        sourcePage = row.sourcePage,
        quote = row.quote,
        chunkId = row.chunkId,
        pdfSource = pdf?.let { PdfSource(it, checkNotNull(row.sourcePage), row.quote) },
        edited = row.edited,
        origin = row.origin,
        createdAt = row.createdAt,
        approvedAt = row.approvedAt,
        options = if (question) options else emptyList(),
        answer = if (question) payload.text("answer") else null,
        images = (payload["images"] as? JsonObject) ?: JsonObject(emptyMap()),
    )
}

/** What the review decided for the items it was asked about, before anything is written. */
private class Decision(val approve: List<ReviewRow>, val discard: List<ReviewRow>, val skipped: Int)

/** Review of the items a generation left: list, approve, discard, edit, restore and bulk actions. */
internal class ReviewService(private val nowMs: () -> Long, private val pictures: ImageService) {
    suspend fun list(store: WorkspaceStore, input: ReviewListInput): Result<ReviewList> {
        val run = store.run(input.runId)
            ?: return fail(ErrorCode.RUN_NOT_FOUND, "Não existe geração com id ${input.runId}.")
        val status = input.status?.name?.lowercase()
        return Result.Ok(
            ReviewList(
                run = runViewOf(run),
                items = store.reviewItems(input.runId, status, LIST_LIMIT, 0).map(::itemOf),
                counts = ReviewCounts(
                    store.countItems(input.runId, "draft"),
                    store.countItems(input.runId, "approved"),
                    store.countItems(input.runId, "discarded"),
                ),
            ),
        )
    }

    suspend fun runs(store: WorkspaceStore): RunList = RunList(store.reviewableRuns(RUNS_LISTED).map(::runViewOf))

    suspend fun get(store: WorkspaceStore, itemId: Int): Result<ReviewDetail> {
        val row = store.reviewItem(itemId) ?: return itemNotFound(itemId)
        return Result.Ok(ReviewDetail(itemOf(row), row.chunkId?.let { store.chunkText(it) }))
    }

    /** Approves drafts and discards drafts; anything else counts as skipped. Repeated ids count once. */
    private suspend fun decide(store: WorkspaceStore, approve: List<Int>, discard: List<Int>): Decision {
        val approveSet = approve.distinct()
        val toApprove = mutableListOf<ReviewRow>()
        val toDiscard = mutableListOf<ReviewRow>()
        var skipped = 0
        for (id in approveSet) {
            val row = store.reviewItem(id)
            if (row != null && row.status == "draft") toApprove += row else skipped++
        }
        for (id in discard.distinct()) {
            val row = store.reviewItem(id)
            if (row != null && row.status == "draft" && id !in approveSet) toDiscard += row else skipped++
        }
        return Decision(toApprove, toDiscard, skipped)
    }

    suspend fun review(store: WritableWorkspaceStore, approve: List<Int>, discard: List<Int>): ReviewResult {
        val decision = decide(store, approve, discard)
        val now = Iso.format(nowMs())
        store.write {
            for (row in decision.approve) {
                setItemStatus(row.id, "approved", now)
                bumpRun(row.runId, 1, if (row.edited) 0 else 1, 0)
            }
            for (row in decision.discard) {
                setItemStatus(row.id, "discarded", null)
                bumpRun(row.runId, 0, 0, 1)
            }
        }
        return ReviewResult(decision.approve.size, decision.discard.size, decision.skipped)
    }

    suspend fun approveAll(store: WritableWorkspaceStore, runId: Int): ReviewResult {
        val ids = store.reviewItems(runId, "draft", ALL_DRAFTS, 0).map { it.id }
        return review(store, ids, emptyList())
    }

    suspend fun discardApproved(store: WritableWorkspaceStore, itemId: Int): Result<DiscardedFlag> {
        val row = store.reviewItem(itemId) ?: return itemNotFound(itemId)
        if (row.status != "approved") return Result.Ok(DiscardedFlag(false))
        store.write { setItemStatus(itemId, "discarded", null) }
        return Result.Ok(DiscardedFlag(true))
    }

    suspend fun restore(store: WritableWorkspaceStore, itemId: Int): Result<RestoredStatus> {
        val row = store.reviewItem(itemId) ?: return itemNotFound(itemId)
        if (row.status != "discarded") return Result.Ok(RestoredStatus(null))
        val status = if (row.approvedAt == null) ItemStatus.DRAFT else ItemStatus.APPROVED
        store.write {
            setItemStatus(itemId, status.name.lowercase(), null)
            // A draft discarded in the review no longer counts as discarded there.
            if (status == ItemStatus.DRAFT) bumpRun(row.runId, 0, 0, -1)
        }
        return Result.Ok(RestoredStatus(status))
    }

    suspend fun bulk(
        store: WritableWorkspaceStore,
        ids: List<Int>,
        action: BulkAction,
        topicName: String?,
    ): BulkResult {
        val unique = ids.distinct()
        val rows = unique.associateWith { store.reviewItem(it) }
        val cleaned = if (action == BulkAction.TOPIC) topicName?.let(::cleanTopic) else null
        val existing = cleaned?.let { store.topicIdByLowerName(it.lowercase()) }
        val now = Iso.format(nowMs())
        var changed = 0
        store.write {
            val topicId = cleaned?.let { existing ?: insertTopic(it) }
            for (id in unique) {
                val row = rows.getValue(id)
                if (row != null && bulkOne(row, action, topicId, now)) changed++
            }
        }
        return BulkResult(changed, unique.size - changed)
    }

    suspend fun edit(store: WritableWorkspaceStore, input: ReviewEditInput): Result<ReviewItem> {
        val row = store.reviewItem(input.itemId)
        return when {
            row == null -> itemNotFound(input.itemId)
            row.status == "discarded" -> invalid(null, "Itens descartados não podem ser editados.")
            else -> edit(store, row, input)
        }
    }

    private suspend fun edit(
        store: WritableWorkspaceStore,
        row: ReviewRow,
        input: ReviewEditInput,
    ): Result<ReviewItem> {
        val changedImages = input.images != null
        val wanted = cleanImages(input.images as? JsonObject)
        if (wanted != null && pictures.missing(input.workspaceId, store, hashesOf(wanted)).isNotEmpty()) {
            return fail(ErrorCode.IMAGE_NOT_FOUND, IMAGE_GONE)
        }
        val next = when (val edited = editedPayload(row, input)) {
            is Result.Fail -> return edited
            is Result.Ok -> edited.data
        }
        val name = input.topic?.let(::cleanTopic)
        val existing = name?.let { store.topicIdByLowerName(it.lowercase()) }
        val changed = next.toString() != parse(row.payloadJson).toString()
        store.write {
            val topicId = name?.let { existing ?: insertTopic(it) }
            updateItem(row.id, if (changed) next.toString() else null, topicId)
        }
        // Pictures taken out of the item (or replaced) may now be unused; recent ones are kept.
        if (changedImages) pictures.sweep(input.workspaceId, store)
        return Result.Ok(itemOf(checkNotNull(store.reviewItem(row.id))))
    }
}

/** Applies a bulk [action] to one item; `false` when the item is not in a state the action applies to. */
private fun ReviewWriter.bulkOne(row: ReviewRow, action: BulkAction, topicId: Int?, now: String): Boolean =
    when (action) {
        BulkAction.TOPIC -> {
            updateItem(row.id, null, topicId)
            true
        }

        BulkAction.DISCARD -> (row.status == "draft" || row.status == "approved") && discardOne(row)

        BulkAction.RESTORE -> row.status == "discarded" && restoreOne(row)

        BulkAction.APPROVE -> row.status == "draft" && approveOne(row, now)
    }

private fun ReviewWriter.discardOne(row: ReviewRow): Boolean {
    setItemStatus(row.id, "discarded", null)
    if (row.status == "draft") bumpRun(row.runId, 0, 0, 1)
    return true
}

private fun ReviewWriter.restoreOne(row: ReviewRow): Boolean {
    val draft = row.approvedAt == null
    setItemStatus(row.id, if (draft) "draft" else "approved", null)
    if (draft) bumpRun(row.runId, 0, 0, -1)
    return true
}

private fun ReviewWriter.approveOne(row: ReviewRow, now: String): Boolean {
    setItemStatus(row.id, "approved", now)
    bumpRun(row.runId, 1, if (row.edited) 0 else 1, 0)
    return true
}
