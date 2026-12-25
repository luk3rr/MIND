/*
 * Filename: NovoItemModel.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.assist.ProposedField
import com.luk3rr.mind.core.assist.applyFields
import com.luk3rr.mind.core.assist.changedFields
import com.luk3rr.mind.core.contract.AssistAction
import com.luk3rr.mind.core.contract.AssistInput
import com.luk3rr.mind.core.contract.AuthoredOrigin
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.CreateItemInput
import com.luk3rr.mind.core.contract.CreatedItem
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.ItemSource
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.contract.ResolveSourceInput
import com.luk3rr.mind.core.contract.ResolvedSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SelectionDraft
import com.luk3rr.mind.core.contract.SourceMatch
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val MAX_OPTIONS = 5
private const val MIN_OPTIONS = 2
private const val LETTERS = "ABCDE"

/** The longest quote an item keeps. */
private const val MAX_QUOTE = 2000

/** What checking a source tells the person. */
internal fun matchText(resolved: ResolvedSource) = when (resolved.match) {
    SourceMatch.FULL -> "Trecho encontrado em ${resolved.materialTitle}."
    SourceMatch.PARTIAL -> "Só o começo está no material; o item guarda: \"${resolved.quote}\"."
    SourceMatch.NONE -> "Não achei esse texto no material (nesta página); o item guarda o texto sem ligação."
}

/** The form of an item written by hand: what is typed, the optional source in a material, and saving it. */
@Suppress("TooManyFunctions") // one small function per thing the person does in the form
class NovoItemModel(private val core: CoreApi, private val workspaceId: Int) {
    var open by mutableStateOf(false)
        private set
    var isQuestion by mutableStateOf(false)
    var cardSubtype by mutableStateOf(CardSubtype.QA)
    var questionSubtype by mutableStateOf(QuestionSubtype.MULTIPLE_CHOICE)
    var front by mutableStateOf("")
    var back by mutableStateOf("")
    var statement by mutableStateOf("")
    var explanation by mutableStateOf("")
    var answer by mutableStateOf("A")
    var topic by mutableStateOf("")
    var page by mutableStateOf("")
    var quote by mutableStateOf("")
    var materialId: Int? by mutableStateOf(null)

    /** First and last page of the passage the form started from; the last counts only while the page is the first. */
    private var passageEnd: Pair<Int, Int>? = null

    private fun lastPageFor(first: Int?): Int? = passageEnd?.takeIf { first != null && it.first == first }?.second

    /** Whether the item is typed here or made from what was marked in the reader. */
    private var origin = AuthoredOrigin.MANUAL

    /** Told once when the form that was opened for a draft saves it. */
    private var onSaved: ((CreateItemInput, CreatedItem) -> Unit)? = null

    /** The pictures of the item by field, already stored; empty when it has none. */
    var images: JsonObject by mutableStateOf(JsonObject(emptyMap()))
    val options = mutableStateListOf(FeedbackOption("A", "", ""), FeedbackOption("B", "", ""))
    var materials: List<MaterialView> by mutableStateOf(emptyList())
        private set
    var match: ResolvedSource? by mutableStateOf(null)
        private set
    var problem: String? by mutableStateOf(null)
        private set

    /** What the model proposed for the item, until the person uses it or throws it away. */
    var proposal: ItemDraft? by mutableStateOf(null)
        private set

    /** What the proposal cost, in dollars, when the provider said. */
    var proposalCost: Double? by mutableStateOf(null)
        private set
    var asking by mutableStateOf(false)
        private set

    /** What the person asks the model to change, for the "adjust" action. */
    var instruction by mutableStateOf("")

    /** What the last saved item was, to tell the person on the screen behind the form. */
    var created: String? by mutableStateOf(null)
        private set

    /** The notice of what was created has been seen. */
    fun dismissCreated() {
        created = null
    }

    suspend fun start() {
        reset()
        open = true
        created = null
        (core.library.list(WorkspaceOnlyInput(workspaceId)) as? Result.Ok)?.let { materials = it.data.materials }
    }

    /** A card about a passage marked in the reader, which stays as its source. */
    suspend fun startFromPassage(material: Int, at: Int, passage: String, last: Int = at) {
        start()
        origin = AuthoredOrigin.READER
        materialId = material
        page = at.toString()
        passageEnd = last.takeIf { it > at }?.let { at to it }
        quote = passage.take(MAX_QUOTE)
    }

    /** A draft the model wrote from a passage, to adjust before saving; [saved] hears of what was stored. */
    suspend fun startFromDraft(
        suggestion: SelectionDraft,
        material: Int,
        at: Int,
        last: Int,
        saved: (CreateItemInput, CreatedItem) -> Unit,
    ) {
        startFromPassage(material, at, suggestion.quote, last)
        topic = suggestion.topic.orEmpty()
        isQuestion = suggestion.draft is QuestionDraft
        when (val draft = suggestion.draft) {
            is CardDraft -> cardSubtype = draft.subtype
            is QuestionDraft -> chooseQuestionSubtype(draft.subtype)
        }
        proposal = suggestion.draft
        useProposal()
        onSaved = saved
    }

    /** A card or a question with a picture cut from a page, on its front or statement. */
    suspend fun startWithPicture(question: Boolean, hash: String) {
        start()
        origin = AuthoredOrigin.READER
        isQuestion = question
        val field = if (question) "statement" else "front"
        images = JsonObject(mapOf(field to JsonArray(listOf(JsonObject(mapOf("hash" to JsonPrimitive(hash)))))))
    }

    fun close() {
        open = false
    }

    private fun reset() {
        origin = AuthoredOrigin.MANUAL
        onSaved = null
        isQuestion = false
        cardSubtype = CardSubtype.QA
        questionSubtype = QuestionSubtype.MULTIPLE_CHOICE
        front = ""
        back = ""
        statement = ""
        explanation = ""
        answer = "A"
        topic = ""
        page = ""
        passageEnd = null
        quote = ""
        materialId = null
        images = JsonObject(emptyMap())
        options.clear()
        options.addAll(listOf(FeedbackOption("A", "", ""), FeedbackOption("B", "", "")))
        match = null
        problem = null
        proposal = null
        proposalCost = null
        instruction = ""
    }

    /** Asks the model to improve, fix or adjust the item; it only proposes, nothing is changed until [useProposal]. */
    suspend fun ask(action: AssistAction) {
        val input = try {
            AssistInput(
                workspaceId,
                action,
                draft(),
                instruction.ifBlank { null },
                topic.ifBlank { null },
                quote.ifBlank { null },
            )
        } catch (_: IllegalArgumentException) {
            problem = "Algum campo passou do tamanho máximo."
            return
        }
        asking = true
        proposal = null
        try {
            when (val result = core.assist.improve(input)) {
                is Result.Ok -> {
                    proposal = result.data.proposal
                    proposalCost = result.data.costUsd
                    problem = null
                }

                is Result.Fail ->
                    problem =
                        result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
            }
        } finally {
            asking = false
        }
    }

    /** Puts the proposal in the fields of the form; the pictures stay as they are. */
    fun useProposal() {
        when (val item = proposal) {
            is CardDraft -> {
                front = item.front
                back = item.back
            }

            is QuestionDraft -> {
                statement = item.statement
                explanation = item.explanation
                answer = item.answer
                if (item.subtype == QuestionSubtype.MULTIPLE_CHOICE && item.options.size >= MIN_OPTIONS) {
                    options.clear()
                    options.addAll(item.options)
                }
            }

            null -> Unit
        }
        discardProposal()
    }

    /** The fields the proposal would change, compared with what is in the form now. */
    val changes: List<ProposedField>
        get() = proposal?.let { next -> runCatching { changedFields(draft(), next) }.getOrNull() }.orEmpty()

    /** Takes one field of the proposal; the proposal goes away once nothing of it differs. */
    fun acceptField(key: String) {
        val next = proposal ?: return
        fill(applyFields(draft(), next, setOf(key)))
        if (changes.isEmpty()) discardProposal()
    }

    private fun fill(item: ItemDraft) {
        when (item) {
            is CardDraft -> {
                front = item.front
                back = item.back
            }

            is QuestionDraft -> {
                statement = item.statement
                explanation = item.explanation
                answer = item.answer
                if (item.options.isNotEmpty()) {
                    options.clear()
                    options.addAll(item.options)
                }
            }
        }
    }

    fun discardProposal() {
        proposal = null
        proposalCost = null
    }

    /** Certo/errado answers are C or E; the other questions answer with one of the letters. */
    fun chooseQuestionSubtype(subtype: QuestionSubtype) {
        questionSubtype = subtype
        answer = if (subtype == QuestionSubtype.CERTO_ERRADO) "C" else "A"
    }

    fun addOption() {
        if (options.size < MAX_OPTIONS) options.add(FeedbackOption(LETTERS[options.size].toString(), "", ""))
    }

    fun removeOption() {
        if (options.size > MIN_OPTIONS) {
            options.removeAt(options.lastIndex)
            if (answer !in options.map { it.key }) answer = "A"
        }
    }

    private fun pageNumber(): Result<Int?> = when {
        page.isBlank() -> Result.Ok(null)

        page.trim().toIntOrNull()?.let { it >= 1 } == true -> Result.Ok(page.trim().toInt())

        else -> com.luk3rr.mind.core.contract.fail(
            com.luk3rr.mind.core.contract.ErrorCode.VALIDATION_ERROR,
            "A página deve ser um número a partir de 1.",
        )
    }

    /** Looks for the typed quote in the material and says how much of it is there. */
    suspend fun check() {
        val id = materialId
        if (id == null || quote.isBlank()) {
            problem = "Escolha o material e escreva o trecho."
            return
        }
        val pageValue = when (val number = pageNumber()) {
            is Result.Fail -> {
                problem = number.error.message
                return
            }

            is Result.Ok -> number.data
        }
        when (
            val result = core.authoring.resolveSource(
                ResolveSourceInput(workspaceId, id, pageValue, quote, lastPageFor(pageValue)),
            )
        ) {
            is Result.Ok -> {
                match = result.data
                problem = null
            }

            is Result.Fail -> problem = result.error.message
        }
    }

    private fun draft(): ItemDraft = if (isQuestion) {
        QuestionDraft(
            questionSubtype,
            statement,
            if (questionSubtype == QuestionSubtype.CERTO_ERRADO) emptyList() else options.toList(),
            answer,
            explanation,
            images.takeIf { it.isNotEmpty() },
        )
    } else {
        CardDraft(cardSubtype, front, back, images.takeIf { it.isNotEmpty() })
    }

    /** Saves the item (born approved); `true` when it was saved, otherwise [problem] says why not. */
    suspend fun save(): Boolean {
        val pageValue = when (val number = pageNumber()) {
            is Result.Fail -> {
                problem = number.error.message
                return false
            }

            is Result.Ok -> number.data
        }
        val input = try {
            val id = materialId
            CreateItemInput(
                workspaceId,
                draft(),
                topic.ifBlank { null },
                if (id != null &&
                    quote.isNotBlank()
                ) {
                    ItemSource(id, pageValue, quote, lastPageFor(pageValue))
                } else {
                    null
                },
                origin,
            )
        } catch (_: IllegalArgumentException) {
            problem = "Algum campo passou do tamanho máximo."
            return false
        }
        return when (val result = core.authoring.create(input)) {
            is Result.Ok -> {
                onSaved?.invoke(input, result.data)
                created = "Item criado e aprovado" +
                    (if (result.data.topicCreated) "; o tópico é novo" else "") +
                    (if (input.source != null && !result.data.sourceLinked) "; o trecho ficou sem ligação" else "") +
                    "."
                open = false
                true
            }

            is Result.Fail -> {
                problem = result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
                false
            }
        }
    }
}
