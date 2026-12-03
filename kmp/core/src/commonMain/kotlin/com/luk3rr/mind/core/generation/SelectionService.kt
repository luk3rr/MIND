/*
 * Filename: generation/SelectionService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.authoring.draftProblem
import com.luk3rr.mind.core.authoring.normalizeForQuote
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SelectionDiscarded
import com.luk3rr.mind.core.contract.SelectionDraft
import com.luk3rr.mind.core.contract.SelectionEstimate
import com.luk3rr.mind.core.contract.SelectionRequest
import com.luk3rr.mind.core.contract.SelectionResult
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.Completion
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.ModelBook
import com.luk3rr.mind.core.llm.ensureReady
import com.luk3rr.mind.core.review.parse
import com.luk3rr.mind.core.review.text
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.topics.cleanTopic
import com.luk3rr.mind.core.workspaces.TextNormalizer

private const val MIN_PASSAGE = 15
private const val MAX_PASSAGE = 8000
private const val MAX_SUBJECT = 200
private const val MAX_INSTRUCTIONS = 1000
private const val OUTPUT_TOKENS_PER_CARD = 150
private const val OUTPUT_TOKENS_PER_QUESTION = 250
private const val PROMPT_OVERHEAD_CHARS = 400
private const val FOUR_OPTIONS = 4
private const val FIVE_OPTIONS = 5

private fun invalidField(field: String, message: String) =
    fail(ErrorCode.VALIDATION_ERROR, message, listOf(FieldError(field, message)))

private fun passageError(request: SelectionRequest): Result.Fail? {
    val length = trimJs(request.text).length
    return when {
        length > MAX_PASSAGE ->
            invalidField("text", "Trecho com mais de $MAX_PASSAGE caracteres: selecione um trecho menor.")

        length < MIN_PASSAGE -> invalidField("text", "Selecione um trecho maior.")

        else -> null
    }
}

private fun askError(request: SelectionRequest): Result.Fail? = when {
    request.quantity?.let { it !in 1..MAX_SELECTION_ITEMS } == true ->
        invalidField("quantity", "Peça de 1 a $MAX_SELECTION_ITEMS itens.")

    request.instructions.orEmpty().length > MAX_INSTRUCTIONS ->
        invalidField("instructions", "Use até $MAX_INSTRUCTIONS caracteres.")

    request.subtype?.let { it !in selectionTypes(request.kind) } == true ->
        invalidField("subtype", "Esse tipo não serve para o que foi pedido.")

    request.subject.orEmpty().length > MAX_SUBJECT -> invalidField("subject", "Use até $MAX_SUBJECT caracteres.")

    else -> null
}

/** True when no type was asked for, or the draft is of the type that was. */
private fun matches(draft: ItemDraft, wanted: String?): Boolean = when {
    wanted == null -> true

    draft is CardDraft -> draft.subtype.name.lowercase() == wanted

    draft is QuestionDraft && wanted == "certo_errado" -> draft.subtype == QuestionSubtype.CERTO_ERRADO

    draft is QuestionDraft ->
        draft.subtype == QuestionSubtype.MULTIPLE_CHOICE &&
            draft.options.size == if (wanted == "multiple_choice_5") FIVE_OPTIONS else FOUR_OPTIONS

    else -> false
}

private fun titleOf(draft: ItemDraft) = when (draft) {
    is CardDraft -> draft.front
    is QuestionDraft -> draft.statement
}

/** The proposals that pass the checks, and the counts of what did not. */
private class Sieve(
    private val request: SelectionRequest,
    private val seen: MutableSet<String>,
    private val normalizer: TextNormalizer,
) {
    private val passage = normalized(trimJs(request.text))
    private val drafts = mutableListOf<SelectionDraft>()
    private var noSource = 0
    private var invalid = 0
    private var duplicate = 0

    private fun normalized(text: String) = normalizeForQuote(text, normalizer)

    private fun wellFormed(draft: ItemDraft): Boolean {
        val letters = draft is CardDraft && draft.subtype != CardSubtype.CLOZE
        return draftProblem(draft, ::normalized) == null && matches(draft, request.subtype) &&
            !dependsOnSource(titleOf(draft), normalizer, letters)
    }

    private fun sourced(quote: String): Boolean {
        val needle = normalized(quote)
        return needle.length >= MIN_QUOTE && needle in passage && quote.length <= MAX_SOURCE_QUOTE
    }

    fun take(proposal: SelectionProposal) {
        val draft = proposal.draft?.takeIf(::wellFormed)
        val quote = trimJs(proposal.quote)
        when {
            draft == null -> invalid += 1
            !sourced(quote) -> noSource += 1
            !seen.add(normalized(titleOf(draft))) -> duplicate += 1
            else -> keep(draft, proposal.topic, quote)
        }
    }

    private fun keep(draft: ItemDraft, topic: String?, quote: String) {
        if (drafts.size >= (request.quantity ?: MAX_SELECTION_ITEMS)) return
        val named = topic?.let(::cleanTopic) ?: request.subject?.let(::cleanTopic)
        drafts += SelectionDraft(draft, named, quote)
    }

    fun result(costUsd: Double?) = SelectionResult(drafts, SelectionDiscarded(noSource, invalid, duplicate), costUsd)
}

/**
 * Writes drafts from a passage the person marked in the reader. Each item is checked as the generation checks it
 * (valid, self-contained, quote inside the passage, not repeated), but nothing is stored: the person saves what they
 * want.
 */
internal class SelectionService(
    private val provider: LlmProvider,
    private val book: ModelBook,
    private val normalizer: TextNormalizer,
) {
    private suspend fun check(store: WorkspaceStore, request: SelectionRequest): Result.Fail? =
        if (store.material(request.materialId) == null) {
            fail(ErrorCode.MATERIAL_NOT_FOUND, "Não existe material com id ${request.materialId}.")
        } else {
            passageError(request) ?: askError(request)
        }

    /** What a request would cost, without asking the model. */
    suspend fun estimate(store: WorkspaceStore, request: SelectionRequest): Result<SelectionEstimate> {
        check(store, request)?.let { return it }
        val card = request.kind == "card"
        val system = if (card) SELECTION_CARD_SYSTEM else SELECTION_QUESTION_SYSTEM
        val chars = system.length + PROMPT_OVERHEAD_CHARS + trimJs(request.text).length +
            request.subject.orEmpty().length + request.instructions.orEmpty().length
        val items = request.quantity ?: (MAX_SELECTION_ITEMS / 2)
        val perItem = if (card) OUTPUT_TOKENS_PER_CARD else OUTPUT_TOKENS_PER_QUESTION
        return Result.Ok(SelectionEstimate(book.estimate(book.generationModel(), chars, items * perItem), chars))
    }

    suspend fun generate(store: WorkspaceStore, request: SelectionRequest): Result<SelectionResult> {
        check(store, request)?.let { return it }
        return try {
            book.ensureReady(provider)
            val seen = store.itemPayloads(request.kind, null).map {
                normalizeForQuote(parse(it).text(if (request.kind == "card") "front" else "statement"), normalizer)
            }.toMutableSet()
            val answer = ask(request)
            val sieve = Sieve(request, seen, normalizer)
            answer.value.forEach(sieve::take)
            Result.Ok(sieve.result(answer.usage.costUsd))
        } catch (failure: LlmException) {
            fail(failure.code, failure.message.orEmpty())
        }
    }

    private suspend fun ask(request: SelectionRequest): Completion<List<SelectionProposal>> {
        val card = request.kind == "card"
        val options = CompleteOptions(
            book.generationModel(),
            purpose = "selection",
            schemaName = if (card) "SelectionCards" else "SelectionQuestions",
        )
        return provider.complete(
            buildSelectionMessages(request),
            if (card) SELECTION_CARD_SCHEMA else SELECTION_QUESTION_SCHEMA,
            options,
            if (card) ::parseSelectionCards else ::parseSelectionQuestions,
        )
    }
}
