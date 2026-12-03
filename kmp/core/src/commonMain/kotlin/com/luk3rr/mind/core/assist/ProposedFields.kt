/*
 * Filename: ProposedFields.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.assist

import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft

private const val LETTERS = "ABCDE"

/** One field of an item that the model proposes to change. */
data class ProposedField(val key: String, val label: String, val before: String, val after: String)

/** A field of a draft: how it is called and how it is read. */
private class Field(val key: String, val label: String, val read: (ItemDraft) -> String)

private fun card(draft: ItemDraft) = draft as CardDraft

private fun question(draft: ItemDraft) = draft as QuestionDraft

private fun optionKey(index: Int) = LETTERS.getOrNull(index)?.toString().orEmpty()

private fun optionFields(count: Int) = (0 until count).flatMap { index ->
    val letter = optionKey(index)
    listOf(
        Field("option:$index:text", "Alternativa $letter") { question(it).options.getOrNull(index)?.text.orEmpty() },
        Field("option:$index:why", "Por quê ($letter)") { question(it).options.getOrNull(index)?.why.orEmpty() },
    )
}

private fun fields(current: ItemDraft, proposed: ItemDraft): List<Field> = when {
    current is CardDraft && proposed is CardDraft ->
        listOf(Field("front", "Frente") { card(it).front }, Field("back", "Verso") { card(it).back })

    current is QuestionDraft && proposed is QuestionDraft ->
        listOf(Field("statement", "Enunciado") { question(it).statement }) +
            optionFields(maxOf(current.options.size, proposed.options.size)) +
            Field("answer", "Resposta correta") { question(it).answer } +
            Field("explanation", "Explicação") { question(it).explanation }

    else -> emptyList()
}

/** The fields of a proposal that differ from the [current] draft, in the order they are shown. */
fun changedFields(current: ItemDraft, proposed: ItemDraft): List<ProposedField> =
    fields(current, proposed).mapNotNull { field ->
        val before = field.read(current)
        val after = field.read(proposed)
        if (before == after) null else ProposedField(field.key, field.label, before, after)
    }

/** The option at [index] with the proposed text or reason, when [wants] asks for it. */
private fun merged(
    index: Int,
    now: FeedbackOption?,
    next: FeedbackOption?,
    wants: (String) -> Boolean,
): FeedbackOption? {
    val text = wants("option:$index:text")
    val why = wants("option:$index:why")
    if (next == null || !(text || why)) return now
    val base = now ?: FeedbackOption(optionKey(index), "", "")
    return base.copy(text = if (text) next.text else base.text, why = if (why) next.why else base.why)
}

private fun applyToQuestion(current: QuestionDraft, proposed: QuestionDraft, keys: Set<String>): QuestionDraft {
    // A statement that is right or wrong has no options of its own to rewrite.
    val options = if (current.options.isEmpty()) {
        current.options
    } else {
        (0 until maxOf(current.options.size, proposed.options.size)).mapNotNull { index ->
            merged(index, current.options.getOrNull(index), proposed.options.getOrNull(index)) { it in keys }
        }
    }
    return QuestionDraft(
        current.subtype,
        if ("statement" in keys) proposed.statement else current.statement,
        options,
        if ("answer" in keys) proposed.answer else current.answer,
        if ("explanation" in keys) proposed.explanation else current.explanation,
        current.images,
    )
}

/** The [current] draft with the fields named by [keys] taken from the proposal; the pictures stay as they are. */
fun applyFields(current: ItemDraft, proposed: ItemDraft, keys: Set<String>): ItemDraft = when {
    current is CardDraft && proposed is CardDraft -> CardDraft(
        current.subtype,
        if ("front" in keys) proposed.front else current.front,
        if ("back" in keys) proposed.back else current.back,
        current.images,
    )

    current is QuestionDraft && proposed is QuestionDraft -> applyToQuestion(current, proposed, keys)

    else -> current
}
