/*
 * Filename: SelectionGeneration.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.AuthoredOrigin
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CreateItemInput
import com.luk3rr.mind.core.contract.CreatedItem
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.ItemSource
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SelectionDraft
import com.luk3rr.mind.core.contract.SelectionRequest

/** Longest passage the model reads, the limit the core checks. */
internal const val MAX_PASSAGE = 8000
private const val MAX_ITEMS = 20

internal fun titleOf(draft: ItemDraft) = when (draft) {
    is CardDraft -> draft.front
    is QuestionDraft -> draft.statement
}

private fun sameText(text: String) = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").lowercase()

/** A draft on the list; [original] is what the model wrote, kept after an edit so a repeat of it is not listed. */
data class DraftRow(
    val id: Int,
    val suggestion: SelectionDraft,
    val original: String,
    val saved: Boolean = false,
    /** Whether the saved item points to its passage in the material. */
    val linked: Boolean = false,
    val problem: String? = null,
)

/**
 * Asks the model for items from a passage marked in the reader and lists them as drafts to save, edit or discard.
 * Nothing is stored until a draft is saved, so closing throws the rest away.
 */
class SelectionGeneration(
    private val core: CoreApi,
    private val workspaceId: Int,
    val materialId: Int,
    val page: Int,
    val lastPage: Int,
    val passage: String,
) {
    var kind by mutableStateOf("card")
        private set
    var subtype: String? by mutableStateOf(null)
    var quantity by mutableStateOf("")
    var subject by mutableStateOf("")
    var instructions by mutableStateOf("")

    /** The estimated cost as a sentence, or `null` while there is none to show. */
    var estimate: String? by mutableStateOf(null)
        private set
    var waiting by mutableStateOf(false)
        private set
    var asked by mutableStateOf(false)
        private set
    var problem: String? by mutableStateOf(null)
        private set
    var discarded by mutableStateOf(0)
        private set
    val rows = mutableStateListOf<DraftRow>()
    private var nextId = 1

    val tooLong = passage.trim().length > MAX_PASSAGE
    val badQuantity get() = quantity.isNotEmpty() && quantity.toIntOrNull()?.let { it in 1..MAX_ITEMS } != true

    /** A type of one kind does not exist in the other. */
    fun chooseKind(next: String) {
        kind = next
        subtype = null
    }

    private fun request() = SelectionRequest(
        workspaceId,
        materialId,
        page,
        passage,
        kind,
        quantity.toIntOrNull(),
        subject.trim().ifEmpty { null },
        subtype,
        instructions.trim().ifEmpty { null },
    )

    suspend fun refreshEstimate() {
        estimate = if (tooLong || badQuantity) {
            null
        } else {
            (core.selection.estimate(request()) as? Result.Ok)?.let { estimateText(it.data.estimatedUsd) }
        }
    }

    suspend fun generate() {
        waiting = true
        problem = null
        try {
            when (val result = core.selection.generate(request())) {
                is Result.Ok -> {
                    val left = result.data.discarded
                    discarded += left.noSource + left.invalid + left.duplicate
                    add(result.data.drafts)
                }

                is Result.Fail -> problem = result.error.message
            }
            asked = true
        } finally {
            waiting = false
        }
    }

    /** A second request can repeat a draft that is still on the list: only the new ones are added. */
    private fun add(drafts: List<SelectionDraft>) {
        val known = rows.flatMap { listOf(sameText(titleOf(it.suggestion.draft)), sameText(it.original)) }.toSet()
        drafts.filter { sameText(titleOf(it.draft)) !in known }
            .forEach { rows.add(DraftRow(nextId++, it, titleOf(it.draft))) }
    }

    fun discard(row: DraftRow) {
        rows.removeAll { it.id == row.id }
    }

    suspend fun save(row: DraftRow) {
        val found = row.suggestion
        val input = CreateItemInput(
            workspaceId,
            found.draft,
            found.topic,
            ItemSource(materialId, page, found.quote, lastPage.takeIf { it > page }),
            AuthoredOrigin.READER,
        )
        when (val result = core.authoring.create(input)) {
            is Result.Ok -> saved(row.id, input, result.data)
            is Result.Fail -> replace(row.id) { it.copy(problem = result.error.message) }
        }
    }

    private fun replace(id: Int, change: (DraftRow) -> DraftRow) {
        val index = rows.indexOfFirst { it.id == id }
        if (index >= 0) rows[index] = change(rows[index])
    }

    /** Marks a row as stored; what was stored (perhaps edited) replaces the generated text. */
    fun saved(id: Int, input: CreateItemInput, created: CreatedItem) = replace(id) {
        val suggestion = SelectionDraft(input.draft, input.topic, input.source?.quote ?: it.suggestion.quote)
        it.copy(suggestion = suggestion, saved = true, linked = created.sourceLinked, problem = null)
    }
}
