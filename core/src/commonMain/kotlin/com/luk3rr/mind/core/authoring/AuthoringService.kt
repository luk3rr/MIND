/*
 * Filename: authoring/AuthoringService.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.authoring

import com.luk3rr.mind.core.contract.AuthoredOrigin
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CreateItemInput
import com.luk3rr.mind.core.contract.CreatedItem
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.ResolveSourceInput
import com.luk3rr.mind.core.contract.ResolvedSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SourceMatch
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.images.hashesOf
import com.luk3rr.mind.core.review.invalid
import com.luk3rr.mind.core.store.NewItem
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.topics.cleanTopic
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.serialization.json.JsonObject

/** The most pages a quote is looked for on. */
private const val MAX_SPAN = 40

/** Text of a chunk (or of two chunks across a page break) the quote can be in, with the page it starts on. */
internal class PlacedSource(val source: ResolvedSource, val page: Int?)

private class Place(val chunkId: Int, val page: Int?, val text: String)

private const val IMAGE_GONE = "A imagem não foi encontrada. Anexe-a de novo."

/** Creates items written by hand and places the text taken from a material in one of its chunks. */
internal class AuthoringService(
    private val normalizer: TextNormalizer,
    private val nowMs: () -> Long,
    private val pictures: ImageService,
) {
    private fun norm(text: String) = normalizeForQuote(text, normalizer)

    suspend fun resolve(store: WorkspaceStore, input: ResolveSourceInput): Result<ResolvedSource> =
        when (val placed = resolveAt(store, input)) {
            is Result.Fail -> placed
            is Result.Ok -> Result.Ok(placed.data.source)
        }

    /** [resolve] with the page where the quote that was placed starts. */
    suspend fun resolveAt(store: WorkspaceStore, input: ResolveSourceInput): Result<PlacedSource> {
        val material = store.material(input.materialId)
            ?: return fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id ${input.materialId}.")
        val text = trimJs(input.text)
        val places = placesOf(store, input)
        fun find(candidate: String): Place? {
            val needle = norm(candidate)
            return if (needle.isEmpty()) null else places.firstOrNull { needle in it.text }
        }
        find(text)?.let {
            return Result.Ok(PlacedSource(ResolvedSource(SourceMatch.FULL, it.chunkId, text, material.title), it.page))
        }
        // A beginning that is found stays found when it is shortened, so the longest one is searched.
        var low = 1
        var high = text.length - 1
        var best: Pair<Int, Place>? = null
        while (low <= high) {
            val middle = (low + high) / 2
            val hit = find(text.substring(0, middle))
            if (hit != null) {
                best = middle to hit
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        val found = best?.takeIf { norm(text.substring(0, it.first)).length >= MIN_QUOTE_CHARS }
        val resolved = if (found != null) {
            val quote = trimJs(text.substring(0, found.first))
            PlacedSource(
                ResolvedSource(SourceMatch.PARTIAL, found.second.chunkId, quote, material.title),
                found.second.page,
            )
        } else {
            PlacedSource(ResolvedSource(SourceMatch.NONE, null, text, material.title), null)
        }
        return Result.Ok(resolved)
    }

    /**
     * Where the text can be: each chunk of the pages asked for and, for every two neighbouring pages, the last chunk of
     * the first joined to the first chunk of the second, so a quote that crosses the break is found whole.
     */
    private suspend fun placesOf(store: WorkspaceStore, input: ResolveSourceInput): List<Place> {
        val first = input.page
        val numbers: List<Int?> = if (first == null) {
            listOf(null)
        } else {
            (first..minOf(input.lastPage ?: first, first + MAX_SPAN - 1)).toList()
        }
        val pages = numbers.map { page ->
            page to store.pageChunks(input.materialId, page).map { it.id to norm(it.text) }
        }
        return buildList {
            pages.forEach { (page, chunks) -> chunks.forEach { add(Place(it.first, page, it.second)) } }
            pages.zipWithNext().forEach { (before, after) ->
                val tail = before.second.lastOrNull()
                val head = after.second.firstOrNull()
                if (tail != null && head != null) add(Place(tail.first, before.first, tail.second + " " + head.second))
            }
        }
    }

    suspend fun create(store: WritableWorkspaceStore, input: CreateItemInput): Result<CreatedItem> {
        val draft = input.draft
        val problem = draftProblem(draft, ::norm)
        val refused = if (problem != null) {
            invalid(problem.field, problem.message)
        } else {
            missingPicture(store, input.workspaceId, draft.images as? JsonObject)
        }
        if (refused != null) return refused
        val source = input.source?.let {
            when (
                val resolved = resolveAt(
                    store,
                    ResolveSourceInput(input.workspaceId, it.materialId, it.page, it.quote, it.lastPage),
                )
            ) {
                is Result.Fail -> return resolved
                is Result.Ok -> resolved.data
            }
        }
        val name = input.topic?.let(::cleanTopic)
        val existing = name?.let { store.topicIdByLowerName(it.lowercase()) }
        val origin = input.origin.name.lowercase()
        val run = store.authoredRun(origin, input.source?.materialId)
        val now = Iso.format(nowMs())
        val payload = payloadOf(draft).toString()
        val id = store.write {
            val topicId = name?.let { existing ?: insertTopic(it) }
            val runId = run ?: insertAuthoredRun(origin, input.source?.materialId, now)
            insertItem(itemOf(draft, payload, runId, topicId, input, source?.source, source?.page, now))
        }
        return Result.Ok(CreatedItem(id, name != null && existing == null, source?.source?.chunkId != null))
    }

    /** Every picture an item points to must be stored; otherwise the field at fault is named. */
    private suspend fun missingPicture(store: WorkspaceStore, workspaceId: Int, images: JsonObject?): Result.Fail? {
        for ((field, refs) in images.orEmpty()) {
            val gone = pictures.missing(workspaceId, store, hashesOf(JsonObject(mapOf(field to refs))))
            if (gone.isNotEmpty()) {
                return fail(ErrorCode.IMAGE_NOT_FOUND, IMAGE_GONE, listOf(FieldError("images.$field", IMAGE_GONE)))
            }
        }
        return null
    }

    private fun itemOf(
        draft: ItemDraft,
        payload: String,
        runId: Int,
        topicId: Int?,
        input: CreateItemInput,
        source: ResolvedSource?,
        startPage: Int?,
        now: String,
    ) = NewItem(
        runId = runId,
        kind = if (draft is CardDraft) "card" else "question",
        subtype = subtypeOf(draft),
        payloadJson = payload,
        topicId = topicId,
        chunkId = source?.chunkId,
        sourceTitle = source?.materialTitle.orEmpty(),
        sourcePage = startPage ?: input.source?.page,
        quote = source?.quote.orEmpty(),
        origin = if (input.origin == AuthoredOrigin.MANUAL) "manual" else "reader",
        at = now,
    )
}

private fun subtypeOf(draft: ItemDraft): String = when (draft) {
    is CardDraft -> draft.subtype.name.lowercase()
    is QuestionDraft -> draft.subtype.name.lowercase()
}
