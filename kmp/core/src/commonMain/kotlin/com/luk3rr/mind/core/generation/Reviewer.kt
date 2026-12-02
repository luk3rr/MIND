/*
 * Filename: generation/Reviewer.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.review.text
import com.luk3rr.mind.core.text.trimJs

private const val OUT_OF_SCOPE = "out_of_scope"

/** A second model reads the candidates; what it refuses is counted in the outcome. */
internal class Reviewer(private val judge: Judge) {
    suspend fun cards(request: BatchRequest, candidates: List<Candidate>, outcome: BatchOutcome): List<Candidate> {
        val items = candidates.map {
            val card = checkNotNull(it.proposal.card)
            RelevanceItem(it.chunk.text, trimJs("${trimJs(card.front)}\n${trimJs(card.back)}"))
        }
        val review = judge.relevance(items, request.judgeModel, request.prompt.subject)
        outcome.costUsd += review.costUsd
        return candidates.filterIndexed { index, candidate ->
            if (!review.passed[index]) {
                outcome.outOfScope += 1
                outcome.note("out_of_scope: ${review.reasons[index]}", candidate.proposal.title)
            }
            review.passed[index]
        }
    }

    suspend fun questions(request: BatchRequest, candidates: List<Candidate>, outcome: BatchOutcome): List<Candidate> {
        val items = candidates.map { candidate ->
            val question = checkNotNull(candidate.proposal.question)
            JudgeItem(
                candidate.chunk.text,
                question.statement,
                question.options.map {
                    it.key to it.text
                },
                question.answer,
            )
        }
        val calculation = PROFILES[request.prompt.subtype]?.calculation == true
        val review = judge.support(items, request.judgeModel, calculation, request.prompt.subject)
        outcome.costUsd += review.costUsd
        return candidates.filterIndexed { index, candidate ->
            if (!review.passed[index]) rejected(review.reasons[index], candidate.proposal.title, outcome)
            review.passed[index]
        }
    }

    /** The reviewer starts the reason with `out_of_scope` when the question is about something else. */
    private fun rejected(reason: String, title: String, outcome: BatchOutcome) {
        if (reason.startsWith(OUT_OF_SCOPE)) {
            outcome.outOfScope += 1
            outcome.note(reason, title)
        } else {
            outcome.unsupported += 1
            outcome.note("unsupported: $reason", title)
        }
    }
}
