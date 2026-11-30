/*
 * Filename: SyncEngineTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.IdSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SYNC_ID = "sync-id-1"

/** Two fake devices that paired and share the workspace "Study"; both start with the same data. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Pairing(scope: TestScope) {
    val world = World()
    private var n = 0
    private val ids = IdSource { "id-${++n}" }
    val a = Node("a", world, scope.backgroundScope, 1, ids)
    val b = Node("b", world, scope.backgroundScope, 2, ids)
    lateinit var wa: LocalWorkspace
    lateinit var wb: LocalWorkspace

    suspend fun paired(): Pairing {
        wa = a.catalog.add("Study", "v0")
        wb = b.catalog.add("Study", "v0")
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        b.engine.pair(a.engine.offerPairing().qrText)
        a.engine.syncIdOf(wa.id)
        a.snapshots.workspaces.getValue(wa.folder).syncId = SYNC_ID
        // b gets the same identity and the same data as a, as if a snapshot had already been applied
        b.snapshots.workspaces.getValue(wb.folder).also {
            it.syncId = SYNC_ID
            it.vector = a.snapshots.workspaces.getValue(wa.folder).vector
        }
        a.engine.link(b.id, SYNC_ID, true)
        b.engine.link(a.id, SYNC_ID, true)
        return this
    }

    fun contentA() = a.snapshots.workspaces.getValue(wa.folder).content

    fun contentB() = b.snapshots.workspaces.getValue(wb.folder).content
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncEngineTest {
    @Test
    fun `turning it on opens the port and announces, turning it off closes both`() = runTest {
        val world = World()
        val node = Node("a", world, backgroundScope, 1, IdSource { "x" })
        assertFalse(node.server.running)
        node.engine.setEnabled(true)
        assertTrue(node.server.running)
        assertEquals(node.discovery.announced, node.engine.status.value.port)
        node.engine.setEnabled(false)
        assertFalse(node.server.running)
        assertNull(node.discovery.announced)
        assertNull(node.engine.status.value.port)
    }

    @Test
    fun `stopping closes the port but keeps the choice of the person`() = runTest {
        val node = Node("a", World(), backgroundScope, 1, IdSource { "x" })
        node.engine.setEnabled(true)
        node.engine.stop()
        assertFalse(node.server.running)
        assertTrue(node.state.enabled())
        node.engine.start()
        assertTrue(node.server.running)
    }

    @Test
    fun `an offer needs synchronization on`() = runTest {
        val node = Node("a", World(), backgroundScope, 1, IdSource { "x" })
        assertEquals(SyncErrorCode.SYNC_SETUP, assertFailsWith<SyncException> { node.engine.offerPairing() }.code)
    }

    @Test
    fun `two devices pair with the offer and know each other`() = runTest {
        val pairing = Pairing(this).paired()
        assertEquals(listOf(pairing.a.id), pairing.b.state.paired().map { it.deviceId })
        assertEquals(listOf(pairing.b.id), pairing.a.state.paired().map { it.deviceId })
        assertEquals(pairing.a.fingerprint, pairing.b.state.paired().single().fingerprint)
        assertNotNull(pairing.a.state.paired().single().address)
    }

    @Test
    fun `an expired or wrong offer does not pair`() = runTest {
        val world = World()
        val a = Node("a", world, backgroundScope, 1, IdSource { "x" })
        val b = Node("b", world, backgroundScope, 2, IdSource { "y" })
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        val offer = a.engine.offerPairing().qrText
        world.nowMs += PAIRING_LIFETIME_MS
        assertEquals(SyncErrorCode.OFFER_EXPIRED, assertFailsWith<SyncException> { b.engine.pair(offer) }.code)
        assertEquals(SyncErrorCode.OFFER_INVALID, assertFailsWith<SyncException> { b.engine.pair("nonsense") }.code)
        assertTrue(a.state.paired().isEmpty())
    }

    @Test
    fun `a typed code and the address pair two devices without the fingerprint being known beforehand`() = runTest {
        val world = World()
        val a = Node("a", world, backgroundScope, 1, IdSource { "x" })
        val b = Node("b", world, backgroundScope, 2, IdSource { "y" })
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        val invite = a.engine.offerPairing()
        assertEquals(12, invite.code.replace("-", "").length)
        val device = b.engine.pair(invite.code.lowercase(), PeerAddress("10.0.0.1", 4001))
        assertEquals(a.id, device.deviceId)
        assertEquals(a.fingerprint, b.state.paired().single().fingerprint)
        assertEquals(b.fingerprint, a.state.paired().single().fingerprint)
    }

    @Test
    fun `a wrong code is refused and pairs nothing`() = runTest {
        val world = World()
        val a = Node("a", world, backgroundScope, 1, IdSource { "x" })
        val b = Node("b", world, backgroundScope, 2, IdSource { "y" })
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        a.engine.offerPairing()
        val error = assertFailsWith<SyncException> { b.engine.pair("AAAA-BBBB-CCCC", PeerAddress("10.0.0.1", 4001)) }
        assertEquals(SyncErrorCode.PAIR_REFUSED, error.code)
        assertTrue(a.state.paired().isEmpty() && b.state.paired().isEmpty())
    }

    @Test
    fun `a device in the middle cannot pair even if it relays everything`() = runTest {
        val world = World()
        val a = Node("a", world, backgroundScope, 1, IdSource { "x" })
        val b = Node("b", world, backgroundScope, 2, IdSource { "y" })
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        val invite = a.engine.offerPairing()
        world.impostor = "m".repeat(64)
        val error = assertFailsWith<SyncException> { b.engine.pair(invite.code, PeerAddress("10.0.0.1", 4001)) }
        assertEquals(SyncErrorCode.PAIR_REFUSED, error.code)
        assertTrue(b.state.paired().isEmpty())
    }

    @Test
    fun `a code that is too short or has no address is not even tried`() = runTest {
        val node = Node("a", World(), backgroundScope, 1, IdSource { "x" })
        val short = assertFailsWith<SyncException> { node.engine.pair("ABC", PeerAddress("10.0.0.9", 1)) }
        val lonely = assertFailsWith<SyncException> { node.engine.pair("ABCD-EFGH-JKLM") }
        assertEquals(SyncErrorCode.OFFER_INVALID, short.code)
        assertEquals(SyncErrorCode.OFFER_INVALID, lonely.code)
    }

    @Test
    fun `devices that announce themselves are listed as nearby until they are paired`() = runTest {
        val world = World()
        val a = Node("a", world, backgroundScope, 1, IdSource { "x" })
        val b = Node("b", world, backgroundScope, 2, IdSource { "y" })
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        runCurrent()
        b.discovery.flow.emit(DiscoveredPeer(a.id, "Device a", PeerAddress("10.0.0.1", 4001)))
        runCurrent()
        assertEquals(listOf(a.id), b.engine.status.value.nearby.map { it.deviceId })
        b.engine.pair(a.engine.offerPairing().code, PeerAddress("10.0.0.1", 4001))
        assertTrue(b.engine.status.value.nearby.isEmpty())
    }

    @Test
    fun `the newer side replaces the older and keeps a safety copy`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.snapshots.write(pairing.wa.folder, "v1 from a")
        val outcome = pairing.b.engine.syncNow().single()
        assertEquals(listOf(SyncAction.PULLED), outcome.workspaces.map { it.action })
        assertEquals("v1 from a", pairing.contentB())
        assertEquals(listOf("v0"), pairing.b.snapshots.backups)
        assertEquals(listOf(pairing.wb.folder), pairing.b.catalog.closedFolders)
        assertEquals(
            pairing.a.snapshots.workspaces.getValue(pairing.wa.folder).vector,
            pairing.b.snapshots.workspaces.getValue(pairing.wb.folder).vector,
        )
        assertEquals(listOf(SyncAction.NOTHING), pairing.a.engine.syncNow().single().workspaces.map { it.action })
        assertEquals(listOf("Study"), pairing.b.engine.status.value.lastExchange?.workspaces)
    }

    @Test
    fun `the device with newer data asks the other to fetch it`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.b.snapshots.write(pairing.wb.folder, "v1 from b")
        val outcome = pairing.b.engine.syncNow().single()
        assertEquals(listOf(SyncAction.ASKED_PEER), outcome.workspaces.map { it.action })
        runCurrent()
        assertEquals("v1 from b", pairing.contentA())
    }

    @Test
    fun `a conflict changes nothing until the person chooses, and keeping the other side applies it`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.snapshots.write(pairing.wa.folder, "from a")
        pairing.b.snapshots.write(pairing.wb.folder, "from b")
        val outcome = pairing.b.engine.syncNow().single()
        assertEquals(listOf(SyncAction.CONFLICT), outcome.workspaces.map { it.action })
        assertEquals("from b", pairing.contentB())
        val pending = pairing.b.engine.status.value.conflicts.single()
        assertEquals(pairing.a.id, pending.deviceId)
        assertEquals("Study", pending.workspaceName)

        pairing.b.engine.resolve(pairing.a.id, SYNC_ID, KeepVersion.REMOTE)
        assertEquals("from a", pairing.contentB())
        assertEquals(listOf("from b"), pairing.b.snapshots.backups)
        assertTrue(pairing.b.engine.status.value.conflicts.isEmpty())
    }

    @Test
    fun `keeping this side makes it the newer one and the other device fetches it`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.snapshots.write(pairing.wa.folder, "from a")
        pairing.b.snapshots.write(pairing.wb.folder, "from b")
        pairing.b.engine.syncNow()
        pairing.b.engine.resolve(pairing.a.id, SYNC_ID, KeepVersion.LOCAL)
        runCurrent()
        assertEquals("from b", pairing.contentA())
        assertEquals(listOf("from a"), pairing.a.snapshots.backups)
        assertTrue(pairing.b.engine.status.value.conflicts.isEmpty())
    }

    @Test
    fun `a workspace that is not turned on for a device is neither listed nor served`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.engine.link(pairing.b.id, SYNC_ID, false)
        pairing.a.snapshots.write(pairing.wa.folder, "secret")
        val outcome = pairing.b.engine.syncNow().single()
        assertTrue(outcome.workspaces.isEmpty())
        assertEquals("v0", pairing.contentB())
    }

    @Test
    fun `a workspace the other device offers can be received as a new one`() = runTest {
        val pairing = Pairing(this).paired()
        val extra = pairing.a.catalog.add("Law", "law data")
        val extraId = pairing.a.engine.syncIdOf(extra.id)
        pairing.a.engine.link(pairing.b.id, extraId, true)
        pairing.b.engine.syncNow()
        val offered = pairing.b.engine.status.value.devices.single().available.single()
        assertEquals("Law", offered.name)
        assertFalse(offered.linked)
        pairing.b.engine.link(pairing.a.id, extraId, true)
        pairing.b.engine.syncNow()
        val received = pairing.b.catalog.list().first { it.name == "Law" }
        assertEquals("law data", pairing.b.snapshots.workspaces.getValue(received.folder).content)
    }

    @Test
    fun `a failure while applying is reported and nothing else stops`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.snapshots.write(pairing.wa.folder, "v1")
        pairing.b.snapshots.applyFailure = SyncException(SyncErrorCode.FOLDER_NOT_CLAIMED, "not claimed")
        val workspace = pairing.b.engine.syncNow().single().workspaces.single()
        assertEquals(SyncAction.FAILED, workspace.action)
        assertEquals("not claimed", workspace.message)
        assertEquals("v0", pairing.contentB())
    }

    @Test
    fun `a failed exchange leaves its reason on the device until one works`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.snapshots.write(pairing.wa.folder, "v1")
        pairing.b.snapshots.applyFailure = SyncException(SyncErrorCode.FOLDER_NOT_CLAIMED, "not claimed")
        pairing.b.engine.syncNow()
        val problem = pairing.b.engine.status.value.devices.single().problem
        assertEquals("Study: not claimed", problem?.message)
        assertEquals(pairing.world.nowMs, problem?.atMs)
        pairing.b.snapshots.applyFailure = null
        pairing.b.engine.syncNow()
        assertNull(pairing.b.engine.status.value.devices.single().problem)
        assertEquals("v1", pairing.contentB())
    }

    @Test
    fun `a failure of the exchange the other device asked for is not lost`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.b.snapshots.write(pairing.wb.folder, "v1 from b")
        pairing.a.snapshots.applyFailure = SyncException(SyncErrorCode.WRITER_ACTIVE, "busy")
        pairing.b.engine.syncNow()
        runCurrent()
        assertEquals("Study: busy", pairing.a.engine.status.value.devices.single().problem?.message)
    }

    @Test
    fun `a device that is not on the network has a problem too`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.unreachable = true
        pairing.b.engine.syncNow()
        assertNotNull(pairing.b.engine.status.value.devices.single().problem)
    }

    @Test
    fun `a conflict keeps how much each side had`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.snapshots.write(pairing.wa.folder, "from a, longer")
        pairing.b.snapshots.write(pairing.wb.folder, "from b")
        pairing.b.engine.syncNow()
        val conflict = pairing.b.engine.status.value.conflicts.single()
        assertEquals(6, conflict.localSummary?.cards)
        assertEquals(14, conflict.remoteSummary?.cards)
    }

    @Test
    fun `a device that cannot be reached is a problem of that device only`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.unreachable = true
        val outcome = pairing.b.engine.syncNow().single()
        assertNotNull(outcome.problem)
        assertTrue(outcome.workspaces.isEmpty())
    }

    @Test
    fun `forgetting a device removes it and what was linked to it`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.b.engine.forget(pairing.a.id)
        assertTrue(pairing.b.state.paired().isEmpty())
        assertFalse(pairing.b.state.isLinked(pairing.a.id, SYNC_ID))
        assertTrue(pairing.b.engine.syncNow().isEmpty())
    }

    @Test
    fun `finding a paired device syncs it once, not again within half a minute`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.snapshots.write(pairing.wa.folder, "v1")
        val found = DiscoveredPeer(pairing.a.id, "Device a", PeerAddress(pairing.a.host, 4001))
        runCurrent()
        pairing.b.discovery.flow.emit(found)
        runCurrent()
        assertEquals("v1", pairing.contentB())
        pairing.a.snapshots.write(pairing.wa.folder, "v2")
        pairing.b.discovery.flow.emit(found)
        runCurrent()
        assertEquals("v1", pairing.contentB())
        pairing.world.nowMs += 31_000
        pairing.b.discovery.flow.emit(found)
        runCurrent()
        assertEquals("v2", pairing.contentB())
    }

    @Test
    fun `an address typed by hand is kept only for the device with that certificate`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.b.engine.setAddress(pairing.a.id, pairing.a.host, 4001)
        assertEquals(PeerAddress(pairing.a.host, 4001), pairing.b.state.paired().single().address)
        assertFailsWith<IllegalStateException> { pairing.b.engine.setAddress(pairing.a.id, "10.9.9.9", 1) }
    }

    @Test
    fun `workspaces get a sync id once`() = runTest {
        val pairing = Pairing(this).paired()
        val extra = pairing.a.catalog.add("Law")
        val first = pairing.a.engine.syncIdOf(extra.id)
        assertEquals(first, pairing.a.engine.syncIdOf(extra.id))
        assertEquals(1L, pairing.a.snapshots.workspaces.getValue(extra.folder).vector[pairing.a.id])
    }
}
