/*
 * Filename: ItemsModel.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.BulkInput
import com.luk3rr.mind.core.contract.BulkResult
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.listing.ItemFilter
import com.luk3rr.mind.core.listing.ListSlice
import com.luk3rr.mind.core.listing.sortedByName
import com.luk3rr.mind.core.study.clozePlain

private const val ITEMS_PER_PAGE = 20

/** What a change in many items did, in a sentence. */
private fun doneText(result: BulkResult) = bulkText(result.changed, result.skipped)

/** Every item of the workspace in one place: find them, fix them and act on many at once. */
@Suppress("TooManyFunctions") // one small function per thing the person can do in the list
class ItemsModel(private val core: CoreApi, private val workspaceId: Int) {
    var all: List<ItemInfo> by mutableStateOf(emptyList())
        private set
    var topics: List<TopicInfo> by mutableStateOf(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var notice: String? by mutableStateOf(null)
        private set
    var filter by mutableStateOf(ItemFilter())
        private set
    var selected: Set<Int> by mutableStateOf(emptySet())
        private set
    val position = ListPosition(ITEMS_PER_PAGE)
    val fix = ItemFix(core, workspaceId)

    /** The items the filters let through, before the search. */
    val filtered: List<ItemInfo> get() = all.filter(filter::accepts)

    fun slice(): ListSlice<ItemInfo> = position.slice(filtered) {
        listOf(clozePlain(it.front), it.back, it.topic.orEmpty(), it.material.orEmpty()).joinToString(" ")
    }

    /** The materials that have items, by title. */
    val materials: List<Pair<Int, String>>
        get() = all.mapNotNull { item -> item.materialId?.let { it to item.material.orEmpty() } }
            .distinctBy { it.first }
            .sortedByName { it.second }

    /** How many items still in use have no topic. */
    val withoutTopic: Int get() = all.count { it.topicId == null && it.status != "discarded" }

    suspend fun load() {
        when (val result = core.listItems(workspaceId)) {
            is Result.Ok -> {
                all = result.data.items
                selected = selected.intersect(all.map { it.id }.toSet())
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
        (core.topics.list(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.let { topics = it.data.topics }
        loaded = true
    }

    /** Changing a filter drops the selection and the search, which were about another list. */
    fun change(next: ItemFilter) {
        if (next == filter) return
        filter = next
        selected = emptySet()
        notice = null
        position.reset()
    }

    fun toggle(id: Int) {
        selected = if (id in selected) selected - id else selected + id
    }

    /** Selects every one of [ids], or unselects them when they are all selected already. */
    fun toggleAll(ids: List<Int>) {
        selected = if (selected.containsAll(ids)) selected - ids.toSet() else selected + ids
    }

    fun clearSelection() {
        selected = emptySet()
    }

    /** Applies [action] to the selected items; the topic is used by [BulkAction.TOPIC] only. */
    suspend fun bulk(action: BulkAction, topic: String? = null) {
        if (selected.isEmpty()) return
        apply(selected.toList(), action, topic, selected)
    }

    /** Applies [action] to one item from its row; the selection stays. */
    suspend fun one(id: Int, action: BulkAction) = apply(listOf(id), action, null, emptySet())

    private suspend fun apply(ids: List<Int>, action: BulkAction, topic: String?, done: Set<Int>) {
        val input = try {
            BulkInput(workspaceId, ids, action, topic)
        } catch (_: IllegalArgumentException) {
            error = "Há itens demais selecionados ou o tópico passou do tamanho máximo."
            return
        }
        when (val result = core.review.bulk(input)) {
            is Result.Ok -> {
                selected = selected - done
                load()
                notice = doneText(result.data)
            }

            is Result.Fail -> error = result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
        }
    }

    /** Saves the edit of the item that is open; the message says why it was refused. */
    suspend fun save(changes: ItemChanges): String? = fix.save(changes).also { if (it == null) load() }
}
