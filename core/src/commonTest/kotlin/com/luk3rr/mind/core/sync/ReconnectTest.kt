/*
 * Filename: ReconnectTest.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Paired devices finding each other again after the network changed. A offered the pairing, B asked for it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReconnectTest {
    @Test
    fun `an exchange asked for by the other device counts for this one too`() = runTest {
        val pairing = Pairing(this).paired()
        assertNotNull(pairing.a.state.paired().single().lastSyncAtMs)
        assertNotNull(pairing.a.engine.status.value.devices.single().lastSyncAtMs)
    }

    @Test
    fun `a device that comes from a new address is reached there afterwards`() = runTest {
        val pairing = Pairing(this).paired()
        val b = pairing.b
        b.engine.setEnabled(false)
        b.host = "10.0.0.99"
        b.engine.setEnabled(true)
        b.engine.syncNow()
        runCurrent()
        assertEquals("10.0.0.99", pairing.a.state.paired().single().address?.host)
        assertNull(pairing.a.engine.syncNow().single().problem)
    }

    @Test
    fun `a device that does not answer is explained in plain words with what to do`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.unreachable = true
        pairing.b.engine.syncNow()
        val problem = pairing.b.state.paired().single().problem?.message.orEmpty()
        assertFalse("cannot connect" in problem, problem)
        assertTrue("Abra o MIND" in problem, problem)
    }

    @Test
    fun `a device that moved is searched for on the network and reached at once`() = runTest {
        val pairing = Pairing(this).paired()
        val a = pairing.a
        val b = pairing.b
        a.engine.setEnabled(false)
        a.host = "10.0.0.77"
        a.engine.setEnabled(true)
        val moved = DiscoveredPeer(a.id, "Device a", PeerAddress(a.host, 4001))
        b.discovery.onSearch = { b.discovery.flow.tryEmit(moved) }
        assertNull(b.engine.syncNow().single().problem)
        assertEquals(moved.address, b.state.paired().single().address)
    }

    @Test
    fun `a device that stops answering is no longer shown as visible and the network is searched for it`() = runTest {
        val pairing = Pairing(this).paired()
        val b = pairing.b
        var searches = 0
        b.discovery.onSearch = { searches++ }
        b.discovery.flow.emit(DiscoveredPeer(pairing.a.id, "Device a", PeerAddress(pairing.a.host, 4001)))
        runCurrent()
        assertTrue(b.engine.status.value.devices.single().online)
        pairing.world.unreachable = true
        b.engine.syncNow()
        assertFalse(b.engine.status.value.devices.single().online)
        val before = searches
        advanceTimeBy(SEARCH_EVERY_MS + 1)
        assertTrue(before >= 1 && searches > before, "searched $searches times")
    }

    @Test
    fun `the status says where this device listens and where each paired one was reached`() = runTest {
        val pairing = Pairing(this).paired()
        assertEquals(PeerAddress(pairing.b.host, 4002), pairing.b.engine.status.value.address)
        assertEquals(PeerAddress(pairing.a.host, 4001), pairing.b.engine.status.value.devices.single().address)
        pairing.b.engine.setEnabled(false)
        assertNull(pairing.b.engine.status.value.address)
    }

    @Test
    fun `the usual port is tried when the stored one went stale`() = runTest {
        val finder = PeerFinder(FakeDiscovery(), defaultPort = 47_653)
        val device = PairedDevice("id", "Tablet", "f", PeerAddress("10.0.0.5", 39_001))
        val tried = mutableListOf<PeerAddress>()
        val reached = finder.reach(device, searching = false) {
            tried += it
            if (it.port != 47_653) throw PeerUnreachableException(Unreachable.NOT_LISTENING)
        }
        assertEquals(PeerAddress("10.0.0.5", 47_653), reached)
        assertEquals(listOf(39_001, 47_653), tried.map { it.port })
    }
}
