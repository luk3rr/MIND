/*
 * Filename: SqlChat.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.ChatReads
import com.luk3rr.mind.core.store.ChatRow
import com.luk3rr.mind.core.store.ChatWriter
import com.luk3rr.mind.core.store.NewChat
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The reads of the chat; one connection, so every call takes the [lock]. */
internal class SqlChatReads(private val driver: SqlDriver, private val lock: Mutex) : ChatReads {
    override suspend fun latestChats(limit: Int): List<ChatRow> = lock.withLock {
        driver.rows(
            "SELECT id, question, answer, supported, citations_json, cost_usd, created_at " +
                "FROM live_chat_message AS chat_message " +
                "ORDER BY id DESC LIMIT ?",
            listOf(limit),
        ) {
            with(Columns(it)) {
                ChatRow(
                    id = checkNotNull(int()),
                    question = checkNotNull(text()),
                    answer = checkNotNull(text()),
                    supported = int() == 1,
                    citationsJson = checkNotNull(text()),
                    costUsd = checkNotNull(real()),
                    createdAt = checkNotNull(text()),
                )
            }
        }
    }
}

/** The writes of the chat, inside the transaction the store opens. */
internal class SqlChatWriter(private val driver: SqlDriver) : ChatWriter {
    override fun insertChat(chat: NewChat): Int {
        driver.run(
            "INSERT INTO chat_message (question, answer, supported, citations_json, model, cost_usd, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
            listOf(
                chat.question,
                chat.answer,
                if (chat.supported) 1 else 0,
                chat.citationsJson,
                chat.model,
                chat.costUsd,
                chat.createdAt,
            ),
        )
        return checkNotNull(driver.rows("SELECT last_insert_rowid()") { Columns(it).int() }.first())
    }

    override fun clearChats(): Int {
        val count = driver.rows("SELECT COUNT(*) FROM live_chat_message") { Columns(it).int() }.first()
        driver.markDeleted("chat_message")
        return checkNotNull(count)
    }
}
