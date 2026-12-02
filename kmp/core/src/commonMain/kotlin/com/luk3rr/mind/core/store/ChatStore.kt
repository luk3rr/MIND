/*
 * Filename: store/ChatStore.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A row of the history of the chat. */
data class ChatRow(
    val id: Int,
    val question: String,
    val answer: String,
    val supported: Boolean,
    val citationsJson: String,
    val costUsd: Double,
    val createdAt: String,
)

data class NewChat(
    val question: String,
    val answer: String,
    val supported: Boolean,
    val citationsJson: String,
    val model: String?,
    val costUsd: Double,
    val createdAt: String,
)

/** The reads of the chat; the defaults are for stores that do not hold it. */
interface ChatReads {
    /** The latest messages, the newest first. */
    suspend fun latestChats(limit: Int): List<ChatRow> = emptyList()
}

/** The writes of the chat, inside the transaction the store opens. */
interface ChatWriter {
    /** Stores a message and returns its id. */
    fun insertChat(chat: NewChat): Int = error("not supported")

    /** Removes the history and tells how many messages it had. */
    fun clearChats(): Int = error("not supported")
}
