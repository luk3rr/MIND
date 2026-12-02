/*
 * Filename: generation/Judge.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.LlmProvider

/** What a reviewer said about each item, in the order they were given, and what asking cost. */
internal class Review(val passed: List<Boolean>, val reasons: List<String>, val costUsd: Double)

/** One verdict per item; a missing, repeated or out-of-range verdict counts against the item. */
private fun reviewOf(size: Int, verdicts: List<VerdictOut>, costUsd: Double, yes: String, no: String): Review {
    val passed = MutableList(size) { false }
    val reasons = MutableList(size) { "no_verdict" }
    val seen = mutableSetOf<Int>()
    for (verdict in verdicts) {
        if (verdict.index !in 0 until size || !seen.add(verdict.index)) continue
        passed[verdict.index] = verdict.passed
        reasons[verdict.index] = verdict.reason.ifEmpty { if (verdict.passed) yes else no }
    }
    return Review(passed, reasons, costUsd)
}

/** A second model reads each item with its source and says whether it may be kept. */
internal class Judge(private val provider: LlmProvider) {
    /** Whether the proposed answer of each question is supported by its excerpt. */
    suspend fun support(items: List<JudgeItem>, model: String, calculation: Boolean, subject: String?): Review {
        val messages = withSelfContainedJudge(buildJudgeMessages(items, calculation, subject))
        val options = CompleteOptions(model, purpose = "judge", schemaName = "JudgeBatch")
        val answer = provider.complete(messages, JUDGE_BATCH_SCHEMA, options, ::parseJudgeBatch)
        return reviewOf(items.size, answer.value, answer.usage.costUsd ?: 0.0, "supported", "unsupported")
    }

    /** Whether each card teaches the subject of its material; the reviewer is told to say no when unsure. */
    suspend fun relevance(items: List<RelevanceItem>, model: String, subject: String?): Review {
        val options = CompleteOptions(model, purpose = "judge", schemaName = "RelevanceBatch")
        val messages = buildRelevanceMessages(items, subject)
        val answer = provider.complete(messages, RELEVANCE_BATCH_SCHEMA, options, ::parseRelevanceBatch)
        return reviewOf(items.size, answer.value, answer.usage.costUsd ?: 0.0, "in_scope", "out_of_scope")
    }
}
