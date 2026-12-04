/*
 * Filename: generation/Screening.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.review.parse
import com.luk3rr.mind.core.review.text
import com.luk3rr.mind.core.store.WorkspaceStore

/** The checks a proposal goes through before a reviewer reads it. */
internal class Screening(private val normalize: (String) -> String) {
    /** The keys of the items that already exist: cards repeat within their type, questions across profiles. */
    suspend fun existing(store: WorkspaceStore, request: BatchRequest): MutableSet<String> {
        val card = request.kind == "card"
        val payloads = store.itemPayloads(request.kind, request.prompt.subtype.takeIf { card })
        return payloads.map { normalize(parse(it).text(if (card) "front" else "statement")) }.toMutableSet()
    }

    private fun quoteProblem(quote: String, chunk: String): String? {
        val needle = normalize(quote)
        return when {
            needle.length < MIN_QUOTE -> "quote_too_short"
            needle !in normalize(chunk) -> "quote_not_in_chunk"
            else -> null
        }
    }

    /** The proposals that are well formed, have a verified source and are not repetitions. */
    fun screen(
        request: BatchRequest,
        proposals: List<Proposal>,
        seen: MutableSet<String>,
        outcome: BatchOutcome,
    ): List<Candidate> {
        val byId = request.prompt.chunks.associateBy { it.id }
        return proposals.mapNotNull { proposal ->
            if (proposal.problem != null) {
                outcome.invalid += 1
                outcome.note(proposal.problem, proposal.title)
                null
            } else {
                sourced(proposal, byId[proposal.source.chunkId], outcome)?.takeIf { unseen(proposal, seen, outcome) }
            }
        }
    }

    /** The proposal with its chunk when the source holds; a part sent only as context is never a source. */
    private fun sourced(proposal: Proposal, chunk: SourceChunk?, outcome: BatchOutcome): Candidate? {
        if (chunk == null || chunk.context) {
            outcome.withoutSource(chunk, proposal.title)
            return null
        }
        val problem = quoteProblem(proposal.source.quote, chunk.text) ?: return Candidate(proposal, chunk)
        outcome.badQuote(problem, proposal.title)
        return null
    }

    fun unseen(proposal: Proposal, seen: MutableSet<String>, outcome: BatchOutcome): Boolean {
        val fresh = seen.add(normalize(proposal.title))
        if (!fresh) outcome.repeated(proposal.title)
        return fresh
    }
}
