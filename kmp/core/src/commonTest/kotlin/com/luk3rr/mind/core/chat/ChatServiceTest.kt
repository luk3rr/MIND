/*
 * Filename: ChatServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.chat

import com.luk3rr.mind.core.ChatApiImpl
import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.contract.ChatAskInput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.Completion
import com.luk3rr.mind.core.llm.FakeBook
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.llm.Usage
import com.luk3rr.mind.core.store.ChatRow
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.NewChat
import com.luk3rr.mind.core.store.SearchRow
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val TEXT = "A membrana controla a passagem de substâncias entre os meios."

private class ChatRows {
    var found = listOf(SearchRow(7, 1, "Biologia", 3, "Membrana", TEXT, -1.0))
    val chats = mutableListOf<NewChat>()
}

private class ChatStoreFake(private val base: MemoryWorkspace, private val rows: ChatRows) :
    WritableWorkspaceStore by base {
    override suspend fun search(match: String, limit: Int) = rows.found.take(limit)

    override suspend fun latestChats(limit: Int) = rows.chats.mapIndexed { i, c ->
        ChatRow(i + 1, c.question, c.answer, c.supported, c.citationsJson, c.costUsd, c.createdAt)
    }.reversed().take(limit)

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T = base.write {
        val outer = this
        object : WorkspaceWriter by outer {
            override fun insertChat(chat: NewChat): Int {
                rows.chats += chat
                return rows.chats.size
            }

            override fun clearChats(): Int = rows.chats.size.also { rows.chats.clear() }
        }.block()
    }
}

private class ChatFactory(private val memory: Memory, private val rows: ChatRows) : StoreFactory by memory {
    // Only the reading side of the fake, as a folder that is not the app's own is opened.
    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore {
        val store = ChatStoreFake(memory.workspace, rows)
        return object : WorkspaceStore by store {}
    }

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore =
        ChatStoreFake(memory.workspace, rows)
}

/** Answers every question with one citation of the first excerpt; [quote] may be made up. */
private class Answerer(var quote: String = TEXT.take(30), var fails: Boolean = false) : LlmProvider {
    override val name = "fake"
    override val requiresConsent = true
    val asked = mutableListOf<List<Message>>()

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        asked += messages
        if (fails) throw LlmException(ErrorCode.PROVIDER_ERROR, "fora do ar")
        val answer = buildJsonObject {
            put("supported", true)
            put("answer", " Controla a passagem. ")
            putJsonArray("citations") {
                repeat(2) {
                    addJsonObject {
                        put("chunk_id", 7)
                        put("quote", quote)
                    }
                }
            }
        }
        return Completion(parse(answer), Usage(1, 1, 0.25))
    }
}

class ChatServiceTest {
    private val rows = ChatRows()
    private val model = Answerer()
    private val book = FakeBook()

    private suspend fun chat(writable: Boolean = true): ChatApiImpl {
        val stores = OpenWorkspaces(
            ChatFactory(Memory(MemoryWorkspace()), rows),
            "/data",
            KnownMigrations(listOf("a0"), emptyList()),
        )
        val row = WorkspaceRow(1, "One", "one", "2026-01-01T00:00:00.000Z")
        assertIs<Result.Ok<*>>(stores.openChecked(row, writable))
        return ChatApiImpl(ChatService(stores, model, book, { it.lowercase() }) { 0L })
    }

    private suspend fun ChatApiImpl.question(text: String) = ask(ChatAskInput(1, text))

    private fun <T> Result<T>.data() = assertIs<Result.Ok<T>>(this).data

    private fun Result<*>.code() = assertIs<Result.Fail>(this).error.code

    @Test
    fun anAnswerKeepsEachVerifiedCitationOnce() = runTest {
        val chat = chat()
        val reply = chat.question("  o que  faz a membrana? ").data()
        assertEquals("o que faz a membrana?", reply.question)
        assertEquals("Controla a passagem.", reply.answer)
        assertTrue(reply.supported)
        assertEquals(listOf(7), reply.citations.map { it.chunkId })
        assertEquals(0.25, reply.costUsd)
        assertTrue(model.asked.single().last().content.contains("[excerpt 7 | Biologia, p. 3]"))
        assertEquals(listOf(reply), chat.history(WorkspaceOnlyInput(1)).data().messages)
        assertEquals(1, chat.clear(WorkspaceOnlyInput(1)).data().cleared)
        assertTrue(chat.history(WorkspaceOnlyInput(1)).data().messages.isEmpty())
    }

    @Test
    fun withoutAVerifiedCitationThereIsNoSupport() = runTest {
        model.quote = "um trecho que não existe em lugar nenhum"
        val reply = chat().question("membrana").data()
        assertFalse(reply.supported)
        assertEquals(NO_SUPPORT, reply.answer)
        assertTrue(reply.citations.isEmpty())
    }

    @Test
    fun theModelIsNotAskedWhenNothingIsFound() = runTest {
        rows.found = emptyList()
        val chat = chat()
        assertFalse(chat.question("membrana").data().supported)
        assertFalse(chat.question("?!").data().supported)
        assertTrue(model.asked.isEmpty())
        assertNull(rows.chats.first().model)
    }

    @Test
    fun refusalsStoreNothing() = runTest {
        val chat = chat()
        assertEquals(ErrorCode.VALIDATION_ERROR, chat.question("  ").code())
        assertEquals(ErrorCode.VALIDATION_ERROR, chat.question("a".repeat(1001)).code())
        book.consent = false
        assertEquals(ErrorCode.CONSENT_REQUIRED, chat.question("membrana").code())
        book.consent = true
        model.fails = true
        assertEquals(ErrorCode.PROVIDER_ERROR, chat.question("membrana").code())
        assertTrue(rows.chats.isEmpty())
    }

    @Test
    fun aFolderThatIsOnlyReadNeverPaysForAnAnswer() = runTest {
        assertIs<Result.Fail>(chat(writable = false).question("membrana"))
        assertTrue(model.asked.isEmpty())
    }
}
