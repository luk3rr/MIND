/*
 * Filename: ScriptedGeneration.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.GenerationApi
import com.luk3rr.mind.core.contract.CancelOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.GenerationEstimate
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.contract.GenerationRunInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RunView
import com.luk3rr.mind.core.contract.fail

/** A generation that remembers what it was asked; a started run shows up in [review] as queued. */
class ScriptedGeneration(private val review: ScriptedReview = ScriptedReview()) : GenerationApi {
    val estimated = mutableListOf<GenerationRequest>()
    val started = mutableListOf<GenerationRequest>()
    val cancelled = mutableListOf<Int>()
    var estimate = GenerationEstimate(0.0123, 4, 1, 900, false)

    /** When set, starting is refused with these field messages. */
    var refusal: List<FieldError>? = null

    override suspend fun estimate(input: GenerationRequest): Result<GenerationEstimate> {
        estimated += input
        return Result.Ok(estimate)
    }

    override suspend fun start(input: GenerationRequest): Result<RunView> {
        refusal?.let { return fail(ErrorCode.VALIDATION_ERROR, "Pedido de geração inválido.", it) }
        started += input
        val created = run(review.runs.size + 1, input.kind, input.subtype, "queued").copy(generated = 0)
        review.runs += created
        return Result.Ok(created)
    }

    override suspend fun cancel(input: GenerationRunInput): Result<CancelOutput> {
        cancelled += input.runId
        val index = review.runs.indexOfFirst { it.id == input.runId }
        review.runs[index] = review.runs[index].copy(status = "cancelled")
        return Result.Ok(CancelOutput(true))
    }

    override suspend fun get(input: GenerationRunInput): Result<RunView> =
        Result.Ok(review.runs.first { it.id == input.runId })
}
