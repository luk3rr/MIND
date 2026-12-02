/*
 * Filename: generation/ReviewPrompts.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.llm.Message

/** A card as the reviewer of its subject reads it. */
internal class RelevanceItem(val excerpt: String, val text: String)

/** A question as the reviewer of its answer reads it. */
internal class JudgeItem(
    val excerpt: String,
    val statement: String,
    val options: List<Pair<String, String>>,
    val answer: String,
)

internal fun buildRelevanceMessages(items: List<RelevanceItem>, subject: String?): List<Message> {
    val blocks = items.mapIndexed { index, item -> "[card $index]\nExcerpt:\n${item.excerpt}\n\nCard:\n${item.text}" }
    return listOf(
        Message("system", RELEVANCE_SYSTEM),
        Message("user", renderSubject(subject) + blocks.joinToString("\n\n")),
    )
}

internal fun buildJudgeMessages(items: List<JudgeItem>, calculation: Boolean, subject: String?): List<Message> {
    val blocks = items.mapIndexed { index, item ->
        val options = item.options.joinToString("\n") { (key, text) -> "  $key) $text" }.ifEmpty { "  (certo/errado)" }
        "[question $index]\nExcerpt:\n${item.excerpt}\n\nStatement: ${item.statement}\n" +
            "Options:\n$options\nProposed answer: ${item.answer}"
    }
    return listOf(
        Message("system", if (calculation) CALCULATION_JUDGE_SYSTEM else JUDGE_SYSTEM),
        Message("user", renderSubject(subject) + blocks.joinToString("\n\n")),
    )
}
