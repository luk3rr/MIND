/*
 * Filename: ChatApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.chat.ChatService
import com.luk3rr.mind.core.contract.ChatAskInput
import com.luk3rr.mind.core.contract.ChatCleared
import com.luk3rr.mind.core.contract.ChatHistory
import com.luk3rr.mind.core.contract.ChatReply
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

/** The chat channels: `chat:history`, `ask` and `clear`. */
interface ChatApi {
    suspend fun history(input: WorkspaceOnlyInput): Result<ChatHistory>

    suspend fun ask(input: ChatAskInput): Result<ChatReply>

    suspend fun clear(input: WorkspaceOnlyInput): Result<ChatCleared>
}

internal class ChatApiImpl(private val chat: ChatService) : ChatApi {
    override suspend fun history(input: WorkspaceOnlyInput) = chat.history(input.workspaceId)

    override suspend fun ask(input: ChatAskInput) = chat.ask(input)

    override suspend fun clear(input: WorkspaceOnlyInput) = chat.clear(input.workspaceId)
}
