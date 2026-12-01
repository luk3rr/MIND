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
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.ResolveSourceInput
import com.luk3rr.mind.core.contract.ResolvedSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SourceMatch
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.review.invalid
import com.luk3rr.mind.core.store.NewItem
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.topics.cleanTopic
import com.luk3rr.mind.core.workspaces.TextNormalizer

private const val IMAGES_UNSUPPORTED = "Anexar imagens ao item ainda não é possível neste app."

/** Creates items written by hand and places the text taken from a material in one of its chunks. */
internal class AuthoringService(private val normalizer: TextNormalizer, private val nowMs: () -> Long) {
    private fun norm(text: String) = normalizeForQuote(text, normalizer)

    suspend fun resolve(store: WorkspaceStore, input: ResolveSourceInput): Result<ResolvedSource> {
        val material = store.material(input.materialId)
            ?: return fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id ${input.materialId}.")
        val text = trimJs(input.text)
        val chunks = store.pageChunks(input.materialId, input.page).map { it.id to norm(it.text) }
        fun find(candidate: String): Int? {
            val needle = norm(candidate)
            return if (needle.isEmpty()) null else chunks.firstOrNull { needle in it.second }?.first
        }
        find(text)?.let { return Result.Ok(ResolvedSource(SourceMatch.FULL, it, text, material.title)) }
        // A beginning that is found stays found when it is shortened, so the longest one is searched.
        var low = 1
        var high = text.length - 1
        var best: Pair<Int, Int>? = null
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
            ResolvedSource(SourceMatch.PARTIAL, found.second, trimJs(text.substring(0, found.first)), material.title)
        } else {
            ResolvedSource(SourceMatch.NONE, null, text, material.title)
        }
        return Result.Ok(resolved)
    }

    suspend fun create(store: WritableWorkspaceStore, input: CreateItemInput): Result<CreatedItem> {
        val draft = input.draft
        val problem = draftProblem(draft, ::norm)
        if (problem != null) return invalid(problem.field, problem.message)
        if (draft.images != null) return invalid("images", IMAGES_UNSUPPORTED)
        val source = input.source?.let {
            when (
                val resolved = resolve(
                    store,
                    ResolveSourceInput(input.workspaceId, it.materialId, it.page, it.quote),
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
            insertItem(itemOf(draft, payload, runId, topicId, input, source, now))
        }
        return Result.Ok(CreatedItem(id, name != null && existing == null, source?.chunkId != null))
    }

    private fun itemOf(
        draft: ItemDraft,
        payload: String,
        runId: Int,
        topicId: Int?,
        input: CreateItemInput,
        source: ResolvedSource?,
        now: String,
    ) = NewItem(
        runId = runId,
        kind = if (draft is CardDraft) "card" else "question",
        subtype = subtypeOf(draft),
        payloadJson = payload,
        topicId = topicId,
        chunkId = source?.chunkId,
        sourceTitle = source?.materialTitle.orEmpty(),
        sourcePage = input.source?.page,
        quote = source?.quote.orEmpty(),
        origin = if (input.origin == AuthoredOrigin.MANUAL) "manual" else "reader",
        at = now,
    )
}

private fun subtypeOf(draft: ItemDraft): String = when (draft) {
    is CardDraft -> draft.subtype.name.lowercase()
    is QuestionDraft -> draft.subtype.name.lowercase()
}
