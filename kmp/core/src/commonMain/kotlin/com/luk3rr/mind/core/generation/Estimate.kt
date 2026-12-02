/*
 * Filename: generation/Estimate.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.contract.GenerationEstimate
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.llm.ModelBook
import com.luk3rr.mind.core.text.trimJs

private const val OUTPUT_TOKENS_PER_QUESTION = 250
private const val JUDGE_TOKENS_PER_QUESTION = 60
private const val OUTPUT_TOKENS_PER_CARD = 150
private const val JUDGE_TOKENS_PER_CARD = 40
private const val PROMPT_OVERHEAD_CHARS = 400

/** Rough size of a card as the relevance judge reads it. */
private const val RELEVANCE_CARD_CHARS = 300

/** Rough size of the items a run of variations starts from. */
private const val SEEDS_CHARS = 15 * 200

private class Sizes(val prompt: Int, val judge: Int, val outputPerItem: Int, val judgePerItem: Int)

private fun charsOf(batch: PlannedBatch) = batch.chunks.sumOf { it.text.length }

private fun chunkChars(request: GenerationRequest, plan: Plan): Int {
    val extra = trimJs(request.instructions.orEmpty()).length + if (request.variations == true) SEEDS_CHARS else 0
    return plan.planned.sumOf(::charsOf) + plan.planned.size * extra
}

/** The judge reads, for each question, its source excerpt (about one chunk). */
private fun questionSizes(request: GenerationRequest, plan: Plan): Sizes {
    val system = QUESTION_SYSTEM.length + (PROFILE_RULES[request.subtype]?.length ?: 0)
    val judge = plan.planned.sumOf {
        it.count * (JUDGE_SYSTEM.length + PROMPT_OVERHEAD_CHARS) + it.count * (charsOf(it) / maxOf(it.chunks.size, 1))
    }
    val prompt = plan.planned.size * (system + PROMPT_OVERHEAD_CHARS) + chunkChars(request, plan)
    return Sizes(prompt, judge, OUTPUT_TOKENS_PER_QUESTION, JUDGE_TOKENS_PER_QUESTION)
}

/** The relevance judge reads, once per batch, its excerpts and the cards written from them. */
private fun cardSizes(request: GenerationRequest, plan: Plan): Sizes {
    val system = CARD_SYSTEM.length + (SUBTYPE_RULES[request.subtype]?.length ?: 0)
    val judge = plan.planned.sumOf {
        RELEVANCE_SYSTEM.length + PROMPT_OVERHEAD_CHARS + charsOf(it) + it.count * RELEVANCE_CARD_CHARS
    }
    val prompt = plan.planned.size * (system + PROMPT_OVERHEAD_CHARS) + chunkChars(request, plan)
    return Sizes(prompt, judge, OUTPUT_TOKENS_PER_CARD, JUDGE_TOKENS_PER_CARD)
}

/** What a request would cost and how much of the material it would send; no cost when a price is not known. */
internal suspend fun estimateOf(book: ModelBook, request: GenerationRequest, plan: Plan): GenerationEstimate {
    val sizes = if (request.kind == "question") questionSizes(request, plan) else cardSizes(request, plan)
    val generation = book.estimate(book.generationModel(), sizes.prompt, request.quantity * sizes.outputPerItem)
    val judging = book.estimate(book.judgeModel(), sizes.judge, request.quantity * sizes.judgePerItem)
    return GenerationEstimate(
        estimatedUsd = if (generation == null || judging == null) null else generation + judging,
        chunks = plan.chunkCount,
        batches = plan.planned.size,
        promptChars = sizes.prompt + sizes.judge,
        onlyQuestions = plan.onlyQuestions,
    )
}
