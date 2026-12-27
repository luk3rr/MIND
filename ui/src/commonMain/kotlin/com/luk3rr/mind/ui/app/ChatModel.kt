/*
 * Filename: ChatModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ChatAskInput
import com.luk3rr.mind.core.contract.ChatReply
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

internal const val MAX_QUESTION_SHOWN = 1000

/** The chat with the material of a workspace: the history, the question being written and its answer. */
class ChatModel(private val core: CoreApi, private val workspaceId: Int) {
    /** The newest first. */
    var messages: List<ChatReply> by mutableStateOf(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var question by mutableStateOf("")
        private set
    var asking by mutableStateOf(false)
        private set
    var error: String? by mutableStateOf(null)
        private set

    /** Whether the last question was refused for the lack of the key or the consent. */
    var refusedForSetup by mutableStateOf(false)
        private set

    val canAsk: Boolean get() = !asking && question.isNotBlank()

    fun type(text: String) {
        question = text.take(MAX_QUESTION_SHOWN)
        error = null
    }

    suspend fun load() {
        when (val result = core.chat.history(WorkspaceOnlyInput(workspaceId))) {
            is Result.Ok -> messages = result.data.messages.asReversed()
            is Result.Fail -> error = result.error.message
        }
        loaded = true
    }

    /** Asks the question as written; it stays in the field when it is refused. */
    suspend fun ask() {
        if (!canAsk) return
        asking = true
        error = null
        refusedForSetup = false
        try {
            when (val result = core.chat.ask(ChatAskInput(workspaceId, question))) {
                is Result.Ok -> {
                    messages = listOf(result.data) + messages.filter { it.id != result.data.id }
                    question = ""
                }

                is Result.Fail -> {
                    error = result.error.fields?.firstOrNull()?.message ?: result.error.message
                    refusedForSetup = result.error.asksForSetup()
                }
            }
        } finally {
            asking = false
        }
    }

    suspend fun clear() {
        when (val result = core.chat.clear(WorkspaceOnlyInput(workspaceId))) {
            is Result.Ok -> messages = emptyList()
            is Result.Fail -> error = result.error.message
        }
    }
}
