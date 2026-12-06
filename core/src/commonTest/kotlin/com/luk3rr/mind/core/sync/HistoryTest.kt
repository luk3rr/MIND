/*
 * Filename: HistoryTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.IdSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val PEER = Subject("tablet", "Tablet", SYNC_ID, "Study")

private val ONE_CARD = ExchangeItems(listOf(KindSummary(HistoryKind.CARD, 1)))

private fun row(entity: String, uid: String, vararg values: Pair<String, String?>) =
    RowChange(entity, uid, 1, "a", JsonObject(values.associate { (name, text) -> name to JsonPrimitive(text) }))

private fun history(store: MemoryHistory): ExchangeHistory {
    var n = 0
    return ExchangeHistory(store, IdSource { "e-${++n}" }) { 1_000L }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryTest {
    @Test
    fun `both devices list what travelled, and the sender learns it was applied`() = runTest {
        val pairing = Pairing(this).paired()
        val before = pairing.a.history.entries.size
        pairing.logA().write("x", "from a")
        pairing.b.engine.syncNow()
        runCurrent()

        val received = pairing.b.history.entries.first()
        assertEquals(Direction.RECEIVED to HistoryResult.DONE, received.direction to received.result)
        assertEquals("Study" to "Device a", received.what to received.deviceName)
        val sent = pairing.a.history.entries.first()
        assertEquals(Direction.SENT to HistoryResult.DONE, sent.direction to sent.result)
        assertEquals(received.items, sent.items)
        assertEquals(before + 1, pairing.a.history.entries.size)
    }

    @Test
    fun `an exchange with nothing new is not listed`() = runTest {
        val pairing = Pairing(this).paired()
        val sizes = pairing.a.history.entries.size to pairing.b.history.entries.size
        pairing.b.engine.syncNow()
        runCurrent()
        assertEquals(sizes, pairing.a.history.entries.size to pairing.b.history.entries.size)
    }

    @Test
    fun `a first copy is listed as one on both sides`() = runTest {
        val pairing = Pairing(this).paired()
        val received = pairing.b.history.entries.single()
        assertTrue(received.wholeCopy)
        val sent = pairing.a.history.entries.single()
        assertEquals(Direction.SENT to HistoryResult.DONE, sent.direction to sent.result)
        assertTrue(sent.wholeCopy)
    }

    @Test
    fun `a failure with a workspace is listed with its reason, on both sides when both know of it`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().write("x", "from a")
        pairing.logB().incomplete = true
        pairing.b.engine.syncNow()
        runCurrent()

        val here = pairing.b.history.entries.first()
        assertEquals(HistoryResult.FAILED to "Study", here.result to here.what)
        assertTrue(here.reason.orEmpty().contains("incompleta"))
        val there = pairing.a.history.entries.first()
        assertEquals(Direction.SENT to HistoryResult.FAILED, there.direction to there.result)
    }

    @Test
    fun `a device that cannot be reached is listed without a workspace`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.unreachable = true
        pairing.b.engine.syncNow()
        val failed = pairing.b.history.entries.first()
        assertEquals(HistoryResult.FAILED, failed.result)
        assertNull(failed.what)
        assertEquals("Não foi possível conectar ao aparelho. Nada foi alterado neste aparelho", failed.reason)
    }

    @Test
    fun `a history that cannot be written does not stop the exchange`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.history.broken = true
        pairing.b.history.broken = true
        pairing.logA().write("x", "from a")
        val outcome = pairing.b.engine.syncNow().single()
        assertEquals(listOf(SyncAction.PULLED), pairing.actionsOfB(outcome))
        assertEquals("from a", pairing.logB().content()["x"])
    }

    @Test
    fun `what was sent waits for the answer, which completes, empties or fails it`() = runTest {
        val store = MemoryHistory()
        val history = history(store)
        history.sent(PEER, ONE_CARD)
        assertEquals(HistoryResult.UNCONFIRMED, store.entries.single().result)

        history.confirmed("tablet", SYNC_ID, ExchangeResult("log", 1, applied = true))
        assertEquals(HistoryResult.DONE to ONE_CARD, store.entries.single().let { it.result to it.items })

        history.sent(PEER, ONE_CARD)
        history.confirmed("tablet", SYNC_ID, ExchangeResult("log", 2, applied = true, items = ExchangeItems()))
        assertEquals(1, store.entries.size)

        history.sent(PEER, ONE_CARD)
        history.confirmed("tablet", SYNC_ID, ExchangeResult("log", 3, applied = false, message = "sem espaço"))
        assertEquals(HistoryResult.FAILED to "sem espaço", store.entries.first().let { it.result to it.reason })
    }

    private fun joinedHistory(clock: () -> Long): Pair<MemoryHistory, ExchangeHistory> {
        val store = MemoryHistory()
        var n = 0
        return store to ExchangeHistory(store, IdSource { "j-${++n}" }, clock)
    }

    @Test
    fun `exchanges in a row with the same device are told in one line with the counts added`() = runTest {
        var now = 0L
        val (store, history) = joinedHistory { now }
        val named = ExchangeItems(listOf(KindSummary(HistoryKind.CARD, 2, listOf(NamedChange("a"), NamedChange("b")))))
        history.received(PEER, named)
        now = 60_000
        history.received(PEER, ONE_CARD)
        now = 150_000
        history.received(PEER, ExchangeItems(listOf(KindSummary(HistoryKind.TOPIC, 1))))
        val line = store.entries.single()
        assertEquals(0L to 150_000L, line.fromMs to line.atMs)
        assertEquals(
            listOf(HistoryKind.CARD to 3, HistoryKind.TOPIC to 1),
            line.items.kinds.map {
                it.kind to it.count
            },
        )
        assertEquals(2, line.items.kinds.first().names.size)
    }

    @Test
    fun `a pause longer than two minutes, another device or another direction start a new line`() = runTest {
        var now = 0L
        val (store, history) = joinedHistory { now }
        history.received(PEER, ONE_CARD)
        now = 130_000
        history.received(PEER, ONE_CARD)
        assertEquals(2, store.entries.size)
        history.received(Subject("phone", "Phone", SYNC_ID, "Study"), ONE_CARD)
        assertEquals(3, store.entries.size)
        history.received(PEER.copy(what = "Other"), ONE_CARD)
        assertEquals(4, store.entries.size)
    }

    @Test
    fun `a failure always keeps its own line and the next exchange does not join across it`() = runTest {
        var now = 0L
        val (store, history) = joinedHistory { now }
        history.received(PEER, ONE_CARD)
        now = 10_000
        history.failed(PEER, "sem rede")
        now = 20_000
        history.received(PEER, ONE_CARD)
        assertEquals(
            listOf(HistoryResult.DONE, HistoryResult.FAILED, HistoryResult.DONE),
            store.entries.map {
                it.result
            },
        )
    }

    @Test
    fun `what was sent joins the line before it only after the other device confirms`() = runTest {
        var now = 0L
        val (store, history) = joinedHistory { now }
        history.sent(PEER, ONE_CARD)
        history.confirmed("tablet", SYNC_ID, ExchangeResult("log", 1, applied = true))
        now = 30_000
        history.sent(PEER, ONE_CARD)
        assertEquals(2, store.entries.size)
        history.confirmed("tablet", SYNC_ID, ExchangeResult("log", 2, applied = true))
        assertEquals(2, store.entries.single().items.kinds.single().count)
    }

    @Test
    fun `a whole copy is never joined`() = runTest {
        var now = 0L
        val (store, history) = joinedHistory { now }
        history.received(PEER, ONE_CARD, wholeCopy = true)
        now = 1_000
        history.received(PEER, ONE_CARD)
        assertEquals(2, store.entries.size)
    }

    @Test
    fun `only the newest exchanges are kept`() = runTest {
        val store = MemoryHistory()
        val history = history(store)
        repeat(HISTORY_LIMIT + 5) { history.failed(PEER, "falha $it") }
        assertEquals(HISTORY_LIMIT, store.entries.size)
        assertEquals("falha ${HISTORY_LIMIT + 4}", store.entries.first().reason)
    }

    @Test
    fun `things are counted by kind, with their names and what happened to them`() {
        val card = row("item", "i1", "kind" to "card", "payload_json" to """{"front":"O que é osmose?"}""")
        val question = row("item", "i2", "kind" to "question", "payload_json" to """{"statement":"Defina."}""")
        val reviews = listOf("r1" to "i1", "r2" to "i1", "r3" to "i2")
            .map { (uid, item) -> row("review_log", uid, "item_id" to item) }
        val applied = (listOf(card, question) + reviews).map { Applied(it, Effect.CREATED) }

        val items = itemsOf(Merged.Whole(applied, discarded = 2))

        assertEquals(listOf(HistoryKind.CARD, HistoryKind.QUESTION, HistoryKind.REVIEW), items.kinds.map { it.kind })
        assertEquals(listOf(NamedChange("O que é osmose?", Effect.CREATED)), items.kinds[0].names)
        assertEquals(3 to 2, items.kinds[2].count to items.kinds[2].subjects)
        assertEquals(2, items.replaced)
    }

    @Test
    fun `what is sent says only what was deleted, and rows that only come along are not listed`() {
        val deleted = row("material", "m1", "title" to "Capítulo 3", "deleted_at" to "2026-03-01T00:00:00.000Z")
        val chunk = RowChange("chunk", "c1", 1, "a", JsonObject(mapOf("deleted_at" to JsonNull)))
        val items = itemsSent(ChangeBatch("log", 0, 2, listOf(deleted, chunk)))
        assertEquals(listOf(NamedChange("Capítulo 3", Effect.DELETED)), items.kinds.single().names)
        assertEquals(HistoryKind.OTHER, itemsSent(ChangeBatch("log", 0, 2, listOf(chunk))).kinds.single().kind)
    }

    @Test
    fun `a collection is counted with its name and a workspace put in it only comes along`() {
        val collection = row("collection", "c1", "name" to "Concurso A")
        val link = row("collection_workspace", "c1:w1", "collection_uid" to "c1")
        val items = itemsOf(
            Merged.Whole(listOf(Applied(collection, Effect.CREATED), Applied(link, Effect.CREATED)), 0),
        )
        assertEquals(listOf(HistoryKind.COLLECTION), items.kinds.map { it.kind })
        assertEquals(listOf(NamedChange("Concurso A", Effect.CREATED)), items.kinds.single().names)
    }

    @Test
    fun `a folder is counted with its name and a tag of a material only comes along`() {
        val folder = row("material_folder", "f1", "name" to "Cálculo I")
        val tag = row("material_tag", "t1", "title" to "prova")
        val items = itemsOf(Merged.Whole(listOf(Applied(folder, Effect.CREATED), Applied(tag, Effect.CREATED)), 0))
        assertEquals(listOf(HistoryKind.FOLDER), items.kinds.map { it.kind })
        assertEquals(listOf(NamedChange("Cálculo I", Effect.CREATED)), items.kinds.single().names)
    }
}
