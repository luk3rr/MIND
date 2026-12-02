/*
 * Filename: ScriptedChat.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.ChatApi
import com.luk3rr.mind.core.contract.ChatAskInput
import com.luk3rr.mind.core.contract.ChatCleared
import com.luk3rr.mind.core.contract.ChatHistory
import com.luk3rr.mind.core.contract.ChatReply
import com.luk3rr.mind.core.contract.CitationInfo
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail

internal fun reply(id: Int, question: String, supported: Boolean = true) = ChatReply(
    id,
    question,
    if (supported) "A membrana controla a passagem." else "Não encontrei suporte no material.",
    supported,
    if (supported) {
        listOf(CitationInfo(13, 1, "Biologia celular", 3, null, "Texto do trecho 3"))
    } else {
        emptyList()
    },
    0.0,
    "2026-03-10T15:00:00.000Z",
)

/** A chat that keeps its history in a list; with a [refusal] it does not answer. */
class ScriptedChat(val history: MutableList<ChatReply> = mutableListOf()) : ChatApi {
    val asked = mutableListOf<String>()
    var refusal: String? = null

    override suspend fun history(input: WorkspaceOnlyInput) = Result.Ok(ChatHistory(history.toList()))

    override suspend fun ask(input: ChatAskInput): Result<ChatReply> {
        refusal?.let { return fail(ErrorCode.CONSENT_REQUIRED, it) }
        asked += input.question
        val created = reply(history.size + 1, input.question)
        history += created
        return Result.Ok(created)
    }

    override suspend fun clear(input: WorkspaceOnlyInput): Result<ChatCleared> {
        val count = history.size
        history.clear()
        return Result.Ok(ChatCleared(count))
    }
}
