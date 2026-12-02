/*
 * Filename: chat/ChatService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.chat

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.ChatAskInput
import com.luk3rr.mind.core.contract.ChatCleared
import com.luk3rr.mind.core.contract.ChatHistory
import com.luk3rr.mind.core.contract.ChatReply
import com.luk3rr.mind.core.contract.CitationInfo
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.generation.MIN_QUOTE
import com.luk3rr.mind.core.library.matchQuery
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.ModelBook
import com.luk3rr.mind.core.llm.ensureReady
import com.luk3rr.mind.core.store.ChatRow
import com.luk3rr.mind.core.store.NewChat
import com.luk3rr.mind.core.store.SearchRow
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.collapseSpaces
import com.luk3rr.mind.core.text.trimJs
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

internal const val NO_SUPPORT = "Não encontrei suporte no material para responder a essa pergunta."
private const val MAX_QUESTION_CHARS = 1000
private const val RETRIEVE_LIMIT = 8
private const val HISTORY_LIMIT = 50

private val CITATIONS = ListSerializer(CitationInfo.serializer())

private fun refuse(message: String, field: String) =
    fail(ErrorCode.VALIDATION_ERROR, message, listOf(FieldError("question", field)))

private fun questionProblem(question: String): Result.Fail? = when {
    question.isEmpty() -> refuse("Escreva uma pergunta.", "Informe a pergunta.")

    question.length > MAX_QUESTION_CHARS ->
        refuse("A pergunta é longa demais.", "Use até $MAX_QUESTION_CHARS caracteres.")

    else -> null
}

private fun replyOf(row: ChatRow) = ChatReply(
    row.id,
    row.question,
    row.answer,
    row.supported,
    Json.decodeFromString(CITATIONS, row.citationsJson),
    row.costUsd,
    row.createdAt,
)

/** An answer ready to be stored. */
private class Answered(val text: String, val citations: List<CitationInfo>, val model: String?, val costUsd: Double) {
    val supported get() = citations.isNotEmpty()
}

private fun unsupported(model: String?, costUsd: Double) = Answered(NO_SUPPORT, emptyList(), model, costUsd)

/** Answers questions from the material of the workspace, with verified citations. */
internal class ChatService(
    private val stores: OpenWorkspaces,
    private val provider: LlmProvider,
    private val book: ModelBook,
    private val normalize: (String) -> String,
    private val nowMs: Clock,
) {
    suspend fun history(workspaceId: Int): Result<ChatHistory> = stores.reading(workspaceId) { store ->
        Result.Ok(ChatHistory(store.latestChats(HISTORY_LIMIT).asReversed().map(::replyOf)))
    }

    suspend fun clear(workspaceId: Int): Result<ChatCleared> =
        stores.writing(workspaceId) { store -> Result.Ok(ChatCleared(store.write { clearChats() })) }

    /** Answers one independent question. The model is called only when excerpts were found. */
    suspend fun ask(input: ChatAskInput): Result<ChatReply> {
        val question = collapseSpaces(input.question)
        questionProblem(question)?.let { return it }
        // Searched through the store that writes, so a folder that is only read is refused before the model is paid.
        val match = matchQuery(question)
        val found = stores.writing(input.workspaceId) { store ->
            Result.Ok(if (match == null) emptyList() else store.search(match, RETRIEVE_LIMIT))
        }
        return when (found) {
            is Result.Fail -> found

            is Result.Ok -> if (found.data.isEmpty()) {
                keep(input.workspaceId, question, unsupported(null, 0.0))
            } else {
                answer(input.workspaceId, question, found.data)
            }
        }
    }

    private suspend fun answer(workspaceId: Int, question: String, found: List<SearchRow>): Result<ChatReply> {
        val answered = try {
            book.ensureReady(provider)
            asked(question, found)
        } catch (refused: LlmException) {
            return fail(refused.code, refused.message.orEmpty())
        }
        return keep(workspaceId, question, answered)
    }

    private suspend fun asked(question: String, found: List<SearchRow>): Answered {
        val model = book.generationModel()
        val options = CompleteOptions(model, purpose = "chat", schemaName = "ChatAnswer")
        val done = provider.complete(buildChatMessages(question, found), CHAT_SCHEMA, options, ::parseChatAnswer)
        val citations = verified(done.value, found)
        val cost = done.usage.costUsd ?: 0.0
        val text = trimJs(done.value.answer)
        return if (!done.value.supported || citations.isEmpty() || text.isEmpty()) {
            unsupported(model, cost)
        } else {
            Answered(text, citations, model, cost)
        }
    }

    private fun holds(quote: String, text: String): Boolean {
        val needle = normalize(quote)
        return needle.length >= MIN_QUOTE && needle in normalize(text)
    }

    /** The citations whose quote is really in the excerpt it names, without repetitions. */
    private fun verified(answer: ChatAnswer, found: List<SearchRow>): List<CitationInfo> {
        val byId = found.associateBy { it.chunkId }
        return answer.citations.mapNotNull { cited ->
            byId[cited.chunkId]?.takeIf { holds(cited.quote, it.text) }?.let {
                CitationInfo(it.chunkId, it.materialId, it.materialTitle, it.page, it.section, cited.quote)
            }
        }.distinctBy { it.chunkId to it.quote }
    }

    private suspend fun keep(workspaceId: Int, question: String, answered: Answered): Result<ChatReply> {
        val chat = NewChat(
            question,
            answered.text,
            answered.supported,
            Json.encodeToString(CITATIONS, answered.citations),
            answered.model,
            answered.costUsd,
            Iso.format(nowMs()),
        )
        return stores.writing(workspaceId) { store -> Result.Ok(stored(store, chat)) }
    }

    private suspend fun stored(store: WritableWorkspaceStore, chat: NewChat): ChatReply {
        val id = store.write { insertChat(chat) }
        return replyOf(
            ChatRow(id, chat.question, chat.answer, chat.supported, chat.citationsJson, chat.costUsd, chat.createdAt),
        )
    }
}
