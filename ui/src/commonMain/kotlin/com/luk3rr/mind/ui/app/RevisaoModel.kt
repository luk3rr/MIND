/*
 * Filename: RevisaoModel.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.ReviewApi
import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.BulkInput
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ItemStatus
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewDetail
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.ReviewIdsInput
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewItemInput
import com.luk3rr.mind.core.contract.ReviewList
import com.luk3rr.mind.core.contract.ReviewListInput
import com.luk3rr.mind.core.contract.ReviewResult
import com.luk3rr.mind.core.contract.ReviewRunInput
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.serialization.json.JsonObject

/** The texts of an edit: the front and back (or statement and comment) and the topic. */
class EditedText(val front: String, val back: String, val topic: String)

/** What the person changed in an item; `null` for what stays as it is. */
class ItemChanges(
    val text: EditedText,
    val options: List<FeedbackOption>? = null,
    val answer: String? = null,
    val images: JsonObject? = null,
)

/** Saves the changes of an item; the message says why they were refused, `null` when they were saved. */
internal suspend fun saveItem(review: ReviewApi, workspaceId: Int, item: ReviewItem, changes: ItemChanges): String? {
    val input = try {
        ReviewEditInput(
            workspaceId,
            item.id,
            changes.text.front,
            changes.text.back,
            changes.text.topic.ifBlank { null },
            changes.options,
            changes.answer,
            changes.images,
        )
    } catch (_: IllegalArgumentException) {
        return "Algum campo passou do tamanho máximo."
    }
    return (review.edit(input) as? Result.Fail)?.text()
}

/** Which screen of the review is showing. */
sealed interface ReviewView {
    data object Runs : ReviewView

    data class Items(val run: RunView) : ReviewView
}

/** What the person is told when a change is refused: the fields' messages, else the general one. */
private fun Result.Fail.text(): String = error.fields?.joinToString(" ") { it.message } ?: error.message

/** "1 aprovado", "2 aprovados": the number with its word, in the singular or the plural. */
internal fun countText(count: Int, one: String, many: String) = if (count == 1) "1 $one" else "$count $many"

/** What a review step did, in a sentence: "2 aprovados, 1 ignorado." */
internal fun resultText(result: ReviewResult): String {
    val parts = listOfNotNull(
        result.approved.takeIf { it > 0 }?.let { countText(it, "aprovado", "aprovados") },
        result.discarded.takeIf { it > 0 }?.let { countText(it, "descartado", "descartados") },
        result.skipped.takeIf { it > 0 }?.let { countText(it, "ignorado", "ignorados") },
    )
    return if (parts.isEmpty()) "Nada mudou." else parts.joinToString(", ") + "."
}

/** What a change in many items did, the same in the list of items and in the review. */
internal fun bulkText(changed: Int, skipped: Int): String = countText(changed, "item mudou", "itens mudaram") +
    if (skipped > 0) ", ${countText(skipped, "ignorado", "ignorados")}." else "."

/** What the search of a list of generations reads in one of them. */
internal fun runText(run: RunView) =
    listOf(run.createdAt, runKindLabel(run), runStatusLabel(run), pagesText(run.pageFrom, run.pageTo)).joinToString(" ")

private const val PAGE_SIZE = 10

/** The review of what a generation left: the generations, their items and what the person decides about them. */
@Suppress("TooManyFunctions") // one small function per thing the person can do in the review
class RevisaoModel(private val core: CoreApi, private val workspaceId: Int) {
    var runs: List<RunView> by mutableStateOf(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var notice: String? by mutableStateOf(null)
        private set
    var view: ReviewView by mutableStateOf(ReviewView.Runs)
        private set
    var list: ReviewList? by mutableStateOf(null)
        private set

    /** The status the items are filtered by; `null` shows them all. */
    var filter: ItemStatus? by mutableStateOf(ItemStatus.DRAFT)
        private set
    var selected: Set<Int> by mutableStateOf(emptySet())
        private set
    val runsPosition = ListPosition(PAGE_SIZE)
    val itemsPosition = ListPosition(PAGE_SIZE)

    fun runSlice() = runsPosition.slice(runs) { runText(it) }

    /** The page of the items of the open generation that the search lets through. */
    fun itemSlice() = itemsPosition.slice(list?.items.orEmpty()) { item ->
        (
            listOf(item.front, item.back, item.topic.orEmpty(), item.quote, item.sourceTitle) +
                item.options.map { it.text }
            )
            .joinToString(" ")
    }

    /** The item whose source text is open, with that text. */
    var source: ReviewDetail? by mutableStateOf(null)
        private set

    suspend fun load() {
        when (val result = core.review.generations(WorkspaceOnlyInput(workspaceId))) {
            is Result.Ok -> {
                runs = result.data.runs
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
        loaded = true
    }

    suspend fun open(run: RunView) {
        filter = ItemStatus.DRAFT
        selected = emptySet()
        notice = null
        itemsPosition.reset()
        reload(run.id)
    }

    private suspend fun reload(runId: Int) {
        when (val result = core.review.list(ReviewListInput(workspaceId, runId, filter))) {
            is Result.Ok -> {
                list = result.data
                view = ReviewView.Items(result.data.run)
                selected = selected.intersect(result.data.items.map { it.id }.toSet())
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
    }

    private suspend fun refresh() {
        val shown = view as? ReviewView.Items ?: return
        reload(shown.run.id)
    }

    suspend fun filterBy(status: ItemStatus?) {
        filter = status
        selected = emptySet()
        itemsPosition.reset()
        refresh()
    }

    fun toggle(id: Int) {
        selected = if (id in selected) selected - id else selected + id
    }

    fun selectAll() {
        selected = itemSlice().matched.map { it.id }.toSet()
    }

    fun selectPage() {
        selected = selected + itemSlice().items.map { it.id }
    }

    fun clearSelection() {
        selected = emptySet()
    }

    suspend fun approve(id: Int) = decide { core.review.approve(ReviewIdsInput(workspaceId, listOf(id))) }

    suspend fun discard(id: Int) = decide { core.review.discard(ReviewIdsInput(workspaceId, listOf(id))) }

    suspend fun approveAll() {
        val shown = view as? ReviewView.Items ?: return
        decide { core.review.approveAll(ReviewRunInput(workspaceId, shown.run.id)) }
    }

    private suspend fun decide(block: suspend () -> Result<ReviewResult>) {
        when (val result = block()) {
            is Result.Ok -> {
                notice = resultText(result.data)
                afterChange()
            }

            is Result.Fail -> error = result.text()
        }
    }

    suspend fun discardApproved(id: Int) {
        when (val result = core.review.discardApproved(ReviewItemInput(workspaceId, id))) {
            is Result.Ok -> afterChange()
            is Result.Fail -> error = result.text()
        }
    }

    suspend fun restore(id: Int) {
        when (val result = core.review.restore(ReviewItemInput(workspaceId, id))) {
            is Result.Ok -> afterChange()
            is Result.Fail -> error = result.text()
        }
    }

    /** Applies [action] to the selected items; the topic is used by [BulkAction.TOPIC] only. */
    suspend fun bulk(action: BulkAction, topic: String? = null) {
        val ids = selected.toList()
        if (ids.isEmpty()) return
        when (val result = core.review.bulk(BulkInput(workspaceId, ids, action, topic))) {
            is Result.Ok -> {
                notice = bulkText(result.data.changed, result.data.skipped)
                selected = emptySet()
                afterChange()
            }

            is Result.Fail -> error = result.text()
        }
    }

    /** Saves the edit; the message says why it was refused, `null` when it was saved. */
    suspend fun edit(item: ReviewItem, changes: ItemChanges): String? =
        saveItem(core.review, workspaceId, item, changes).also { if (it == null) afterChange() }

    /** The item as it is saved now; `null` when it no longer exists. */
    suspend fun saved(itemId: Int): ReviewItem? =
        (core.review.get(ReviewItemInput(workspaceId, itemId)) as? Result.Ok)?.data?.item

    suspend fun showSource(item: ReviewItem) {
        when (val result = core.review.get(ReviewItemInput(workspaceId, item.id))) {
            is Result.Ok -> source = result.data
            is Result.Fail -> error = result.text()
        }
    }

    fun closeSource() {
        source = null
    }

    private suspend fun afterChange() {
        error = null
        refresh()
        load()
    }

    fun back() {
        view = ReviewView.Runs
        list = null
        selected = emptySet()
        source = null
        notice = null
    }
}
