/*
 * Filename: LiveSyncTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.IdSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LIVE_SYNC_ID = "live-sync-id"
private const val MINUTE = 60_000L

/** Three fake devices that paired with each other and share one workspace; none of them sees the others yet. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class Trio(private val scope: TestScope) {
    val world = World()
    private var n = 0
    private val ids = IdSource { "live-${++n}" }
    val a = Node("a", world, scope.backgroundScope, 1, ids)
    val b = Node("b", world, scope.backgroundScope, 2, ids)
    val c = Node("c", world, scope.backgroundScope, 3, ids)

    suspend fun setUp(): Trio {
        listOf(a, b, c).forEach { it.engine.setEnabled(true) }
        b.engine.pair(a.engine.offerPairing().qrText)
        c.engine.pair(a.engine.offerPairing().qrText)
        c.engine.pair(b.engine.offerPairing().qrText)
        val made = a.catalog.add("Study")
        a.snapshots.workspaces.getValue(made.folder).syncId = LIVE_SYNC_ID
        log(a).write("base", "v0")
        for ((one, other) in listOf(a to b, a to c, b to a, b to c, c to a, c to b)) {
            one.engine.link(other.id, LIVE_SYNC_ID, true)
        }
        b.engine.syncNow(a.id)
        c.engine.syncNow(a.id)
        scope.runCurrent()
        return this
    }

    fun log(node: Node) = node.snapshots.workspaces.getValue(node.catalog.only().folder).log

    /** [watcher] now sees [seen] on the network. */
    suspend fun sees(watcher: Node, seen: Node) {
        watcher.discovery.flow.emit(DiscoveredPeer(seen.id, "Device ${seen.name}", PeerAddress(seen.host, port(seen))))
        scope.runCurrent()
    }

    private fun port(node: Node) = 4000 + node.host.substringAfterLast('.').toInt()

    /** [node] wrote [key] in the workspace and told the synchronization so, as its store does. */
    suspend fun write(node: Node, key: String, text: String) {
        log(node).write(key, text)
        node.writes.emit(WriteSignal.Workspace(node.catalog.only().folder))
        scope.runCurrent()
    }

    fun pullsTo(syncId: String = LIVE_SYNC_ID) = world.pulls.count { it.second == syncId }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LiveSyncTest {
    private suspend fun TestScope.trio() = Trio(this).setUp()

    @Test
    fun `a write reaches a visible device after the quiet time and not before`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.write(trio.a, "card", "first")
        advanceTimeBy(LIVE_QUIET_MS - 1)
        assertNull(trio.log(trio.b).content()["card"])
        advanceTimeBy(1)
        runCurrent()
        assertEquals("first", trio.log(trio.b).content()["card"])
    }

    @Test
    fun `a burst of writes makes one notice`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        repeat(5) {
            trio.write(trio.a, "card-$it", "text")
            advanceTimeBy(LIVE_QUIET_MS / 2)
        }
        settle()
        assertEquals(5, trio.log(trio.b).content().keys.count { it.startsWith("card-") })
        assertEquals(1, trio.pullsTo())
    }

    @Test
    fun `a burst that never goes quiet is still told after the cap`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        var elapsed = 0L
        while (elapsed < LIVE_CAP_MS) {
            trio.write(trio.a, "card-$elapsed", "text")
            advanceTimeBy(LIVE_QUIET_MS / 2)
            elapsed += LIVE_QUIET_MS / 2
        }
        runCurrent()
        assertTrue(trio.log(trio.b).content().keys.any { it.startsWith("card-") })
    }

    @Test
    fun `a device that has everything is not told, and no writes mean no traffic`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.write(trio.a, "card", "first")
        settle()
        val before = trio.world.pulls.size
        trio.a.writes.emit(WriteSignal.Workspace(trio.a.catalog.only().folder))
        advanceTimeBy(HOUR_MS)
        assertEquals(before, trio.world.pulls.size)
    }

    @Test
    fun `paused, nothing is told and nothing is answered, and resuming catches up`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.b.engine.setPaused(true)
        trio.write(trio.a, "card", "first")
        settle()
        assertNull(trio.log(trio.b).content()["card"], "a paused device does not answer a notice")
        trio.b.engine.setPaused(false)
        settle()
        trio.a.engine.setPaused(true)
        trio.write(trio.a, "second", "text")
        settle()
        assertNull(trio.log(trio.b).content()["second"], "a paused device does not tell")
        trio.a.engine.setPaused(false)
        settle()
        assertEquals("text", trio.log(trio.b).content()["second"])
        assertEquals("first", trio.log(trio.b).content()["card"])
    }

    @Test
    fun `the pause is kept and the manual exchange still works while paused`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.a.engine.setPaused(true)
        assertTrue(trio.a.state.paused())
        assertEquals(LiveState.PAUSED, trio.a.engine.status.value.live)
        trio.write(trio.a, "card", "first")
        trio.a.engine.syncNow(trio.b.id)
        settle()
        assertEquals("first", trio.log(trio.b).content()["card"])
    }

    @Test
    fun `a device found later is told what it missed`() = runTest {
        val trio = trio()
        trio.write(trio.a, "card", "first")
        settle()
        assertNull(trio.log(trio.b).content()["card"])
        trio.b.engine.setPaused(true)
        trio.sees(trio.a, trio.b)
        settle()
        assertNull(trio.log(trio.b).content()["card"])
        trio.b.engine.setPaused(false)
        trio.sees(trio.a, trio.b)
        settle()
        assertEquals("first", trio.log(trio.b).content()["card"])
    }

    @Test
    fun `a change goes on to the third device and settles without bouncing`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.sees(trio.b, trio.a)
        trio.sees(trio.b, trio.c)
        trio.sees(trio.c, trio.b)
        settle()
        trio.world.pulls.clear()
        trio.write(trio.a, "card", "from a")
        settle()
        assertEquals("from a", trio.log(trio.c).content()["card"])
        assertEquals(trio.log(trio.a).content(), trio.log(trio.c).content())
        // a told b and b told c; the exchange of c then asks b back once, as every exchange that has something to give
        assertEquals(listOf(trio.a.id, trio.b.id, trio.c.id), trio.world.pulls.map { it.first })
        val settled = trio.world.pulls.size
        advanceTimeBy(HOUR_MS)
        assertEquals(settled, trio.world.pulls.size, "nothing keeps bouncing between the devices")
    }

    @Test
    fun `an unreachable device is retried later and the status says so`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.world.unreachable = true
        trio.write(trio.a, "card", "first")
        advanceTimeBy(LIVE_QUIET_MS + 1)
        runCurrent()
        assertEquals(LiveState.FAILING, trio.a.engine.status.value.live)
        trio.world.unreachable = false
        advanceTimeBy(LIVE_BACKOFF_MS)
        runCurrent()
        assertEquals("first", trio.log(trio.b).content()["card"])
        assertEquals(LiveState.LIVE, trio.a.engine.status.value.live)
    }

    @Test
    fun `the wait doubles after each failure up to the limit, and the notice still gets there`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.world.unreachable = true
        trio.write(trio.a, "card", "first")
        advanceTimeBy(LIVE_QUIET_MS + 1)
        val firstTry = trio.world.refused
        assertEquals(1, firstTry)
        advanceTimeBy(LIVE_BACKOFF_MS)
        assertEquals(firstTry + 1, trio.world.refused)
        advanceTimeBy(LIVE_BACKOFF_MS * 2 - 1)
        assertEquals(firstTry + 1, trio.world.refused, "the second wait is twice the first")
        advanceTimeBy(1)
        assertEquals(firstTry + 2, trio.world.refused)
        advanceTimeBy(HOUR_MS)
        val perHour = trio.world.refused - (firstTry + 2)
        assertTrue(perHour in 5..8, "after the limit it tries every 10 minutes at most: $perHour")
        trio.world.unreachable = false
        advanceTimeBy(LIVE_BACKOFF_MAX_MS + 1)
        runCurrent()
        assertEquals("first", trio.log(trio.b).content()["card"])
    }

    @Test
    fun `turning synchronization off cancels what was waiting`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.write(trio.a, "card", "first")
        trio.a.engine.setEnabled(false)
        settle()
        assertNull(trio.log(trio.b).content()["card"])
        assertEquals(LiveState.OFF, trio.a.engine.status.value.live)
    }

    @Test
    fun `forgetting a device drops what was owed to it`() = runTest {
        val trio = trio()
        trio.world.unreachable = true
        trio.sees(trio.a, trio.b)
        trio.write(trio.a, "card", "first")
        advanceTimeBy(LIVE_QUIET_MS + 1)
        trio.a.engine.forget(trio.b.id)
        trio.world.unreachable = false
        advanceTimeBy(HOUR_MS)
        assertNull(trio.log(trio.b).content()["card"])
        assertFalse(trio.a.engine.status.value.live == LiveState.FAILING)
    }

    @Test
    fun `a device with a wrong clock refuses and the status says it failed`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.b.skewMs = 10 * MINUTE
        trio.write(trio.a, "card", "first")
        settle()
        assertNull(trio.log(trio.b).content()["card"])
        assertEquals(LiveState.FAILING, trio.b.engine.status.value.live)
    }

    @Test
    fun `the states of the status`() = runTest {
        val trio = trio()
        assertEquals(LiveState.NO_PEER, trio.a.engine.status.value.live)
        trio.sees(trio.a, trio.b)
        assertEquals(LiveState.LIVE, trio.a.engine.status.value.live)
        trio.a.engine.setPaused(true)
        assertEquals(LiveState.PAUSED, trio.a.engine.status.value.live)
    }

    @Test
    fun `the collections are told like the planning`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.a.collections.write("c", "Concurso")
        trio.a.writes.emit(WriteSignal.Collections)
        settle()
        assertEquals("Concurso", trio.b.collections.log.content()["c"])
    }

    @Test
    fun `the planning is told like a workspace`() = runTest {
        val trio = trio()
        trio.sees(trio.a, trio.b)
        trio.a.planning.write("task", "plan it")
        trio.a.writes.emit(WriteSignal.Planning)
        settle()
        assertEquals("plan it", trio.b.planning.log.content()["task"])
    }
}

private const val HOUR_MS = 60 * MINUTE

/** Lets everything that waits less than half a minute happen; `advanceUntilIdle` skips the background scope. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.settle() {
    advanceTimeBy(SETTLE_MS)
    runCurrent()
}

private const val SETTLE_MS = 30_000L
