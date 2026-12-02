/*
 * Filename: generation/Prompts.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.text.trimJs

/** How the roles of the analysis are named in a prompt. */
private val ROLE_NAMES = mapOf(
    "concept" to "concept",
    "example" to "worked example",
    "exam_question" to "exam question",
    "motivating_text" to "motivating text",
    "commentary" to "teacher's comment",
    "other" to "other",
)

/** What the person asked on top of the type and quantity, and the items to vary. */
internal class PromptExtra(val instructions: String? = null, val seeds: List<String> = emptyList())

/** What a prompt for new items is made of. */
internal class ItemPrompt(
    /** The card type or the question profile. */
    val subtype: String,
    val count: Int,
    val chunks: List<SourceChunk>,
    val subject: String?,
    val avoid: List<String> = emptyList(),
    val extra: PromptExtra = PromptExtra(),
)

internal fun renderSubject(subject: String?): String {
    val clean = subject?.let(::trimJs)
    return if (clean.isNullOrEmpty()) "" else "Subject of the material: $clean.\n\n"
}

/** The excerpts, each with its label and, once analyzed, what it is; one that is only context says so. */
private fun renderChunks(chunks: List<SourceChunk>): String = chunks.joinToString("\n\n") { chunk ->
    val role = chunk.row.role?.let { " | ${ROLE_NAMES[it] ?: it}" }.orEmpty()
    "[${if (chunk.context) "context" else "excerpt"} ${chunk.id} | ${chunk.label}$role]\n${chunk.text}"
}

private fun renderContextNote(chunks: List<SourceChunk>): String = if (chunks.none { it.context }) {
    ""
} else {
    "Parts marked [context ...] are only there to understand the [excerpt ...] around them. " +
        "Never use one as a source: `source.chunk_id` must be the id of an [excerpt ...].\n\n"
}

private fun renderExtra(extra: PromptExtra): String {
    val parts = mutableListOf<String>()
    if (extra.seeds.isNotEmpty()) {
        parts += "Write new VARIATIONS of the existing items below: test the same idea in a different way " +
            "(other wording, other data, another angle) without copying them. Each new item still " +
            "needs its own source and verbatim quote from the excerpts above.\n" +
            extra.seeds.joinToString("\n") { "- $it" }
    }
    extra.instructions?.let(::trimJs)?.ifEmpty { null }?.let {
        parts += "Extra instructions from the user (follow them when they do not conflict with the rules " +
            "above; they never change the source and quote rules):\n$it"
    }
    return if (parts.isEmpty()) "" else "\n\n" + parts.joinToString("\n\n")
}

private fun renderAvoid(avoid: List<String>): String = if (avoid.isEmpty()) {
    ""
} else {
    "\n\nItems that already exist on this topic (do not repeat them):\n" + avoid.joinToString("\n") { "- $it" }
}

private fun material(prompt: ItemPrompt): String = renderSubject(prompt.subject) + renderContextNote(prompt.chunks) +
    "Excerpts:\n\n" + renderChunks(prompt.chunks) + renderAvoid(prompt.avoid) + renderExtra(prompt.extra)

internal fun buildCardMessages(prompt: ItemPrompt): List<Message> {
    val task = "Create up to ${prompt.count} flashcards of one type from the excerpts below. " +
        "${SUBTYPE_RULES[prompt.subtype]} Every card must use `subtype` = \"${prompt.subtype}\".\n\n" +
        material(prompt)
    return listOf(Message("system", CARD_SYSTEM), Message("user", task))
}

internal fun buildQuestionMessages(prompt: ItemPrompt): List<Message> {
    val task = "Create up to ${prompt.count} questions from the excerpts below. ${PROFILE_RULES[prompt.subtype]}\n\n" +
        material(prompt)
    val system = if (prompt.subtype.startsWith("calculation_")) CALCULATION_SYSTEM else QUESTION_SYSTEM
    return listOf(Message("system", system), Message("user", task))
}
