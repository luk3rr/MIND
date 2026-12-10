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

internal const val SYNC_ID = "sync-id-1"

/**
 * Two fake devices that paired and share the workspace "Study", which the second received from the first without
 * anyone choosing it: every workspace goes to every paired device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class Pairing(private val scope: TestScope) {
    val world = World()
    private var n = 0
    private val ids = IdSource { "id-${++n}" }
    val a = Node("a", world, scope.backgroundScope, 1, ids)
    val b = Node("b", world, scope.backgroundScope, 2, ids)
    lateinit var wa: LocalWorkspace
    lateinit var wb: LocalWorkspace

    suspend fun paired(): Pairing {
        wa = a.catalog.add("Study")
        a.engine.setEnabled(true)
        b.engine.setEnabled(true)
        b.engine.pair(a.engine.offerPairing().qrText)
        a.snapshots.workspaces.getValue(wa.folder).syncId = SYNC_ID
        logA().write("base", "v0")
        b.engine.syncNow()
        scope.runCurrent()
        wb = b.catalog.list().single()
        return this
    }

    fun logA() = a.snapshots.workspaces.getValue(wa.folder).log

    fun logB() = b.snapshots.workspaces.getValue(wb.folder).log

    fun actionsOfB(outcome: DeviceOutcome) = outcome.workspaces.map { it.action }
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
    fun `a workspace a device does not have arrives whole and is not sent whole again`() = runTest {
        val pairing = Pairing(this).paired()
        assertEquals(mapOf("base" to "v0"), pairing.logB().content())
        assertEquals(listOf(pairing.wb.folder), pairing.b.catalog.closedFolders)
        assertEquals(1, pairing.a.snapshots.sent)
        pairing.logA().write("x", "from a")
        assertEquals(listOf(SyncAction.PULLED), pairing.actionsOfB(pairing.b.engine.syncNow().single()))
        assertEquals(1, pairing.a.snapshots.sent)
        assertEquals("from a", pairing.logB().content()["x"])
        assertEquals(listOf("Study"), pairing.b.engine.status.value.lastExchange?.workspaces)
    }

    @Test
    fun `changes of both sides end on both after one request`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().write("x", "from a")
        pairing.logB().write("y", "from b")
        pairing.b.engine.syncNow()
        runCurrent()
        assertEquals(pairing.logA().content(), pairing.logB().content())
        assertEquals(3, pairing.logA().content().size)
        assertEquals(listOf(SyncAction.NOTHING), pairing.actionsOfB(pairing.b.engine.syncNow().single()))
        assertEquals(1, pairing.a.snapshots.sent)
    }

    @Test
    fun `the device with news asks the other to fetch them`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logB().write("y", "from b")
        assertEquals(listOf(SyncAction.ASKED_PEER), pairing.actionsOfB(pairing.b.engine.syncNow().single()))
        runCurrent()
        assertEquals("from b", pairing.logA().content()["y"])
    }

    @Test
    fun `both ends empty deleted text for each other, and wait for a device that never showed its copy`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().write("x", "from a")
        pairing.b.engine.syncNow()
        runCurrent()
        assertEquals(listOf(pairing.logB().head().logId), pairing.logA().emptied.last())
        assertEquals(listOf(pairing.logA().head().logId), pairing.logB().emptied.last())

        pairing.a.state.save(PairedDevice("dev-c", "Device c", "c".repeat(64)))
        val before = pairing.logA().emptied.size
        pairing.logA().write("y", "again")
        pairing.b.engine.syncNow()
        runCurrent()
        assertEquals(before, pairing.logA().emptied.size)
    }

    @Test
    fun `clocks far apart exchange nothing and say why`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.skewMs = CLOCK_TOLERANCE_MS + 1
        pairing.logA().write("x", "from a")
        val outcome = pairing.b.engine.syncNow().single()
        assertEquals(SyncErrorCode.CLOCK_SKEW, outcome.refusal)
        assertTrue(outcome.problem.orEmpty().contains("data e a hora"))
        assertNull(pairing.logB().content()["x"])
    }

    @Test
    fun `once the date is right again what was written under the wrong one travels`() = runTest {
        val pairing = Pairing(this).paired()
        val day = 86_400_000L
        pairing.a.skewMs = day
        pairing.logA().write("x", "written tomorrow")
        pairing.a.skewMs = 0
        pairing.b.engine.syncNow()
        assertEquals("written tomorrow", pairing.logB().content()["x"])
        assertTrue(pairing.logB().stamps().all { it <= pairing.world.nowMs + CLOCK_TOLERANCE_MS })
    }

    @Test
    fun `a change dated ahead of this clock is refused`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.skewMs = 86_400_000L
        pairing.logA().write("x", "from the future")
        pairing.a.skewMs = 0
        pairing.logA().repairs = false
        val workspace = pairing.b.engine.syncNow().single().workspaces.single()
        assertEquals(SyncAction.FAILED, workspace.action)
        assertNull(pairing.logB().content()["x"])
    }

    @Test
    fun `two devices that write under one identifier are told apart and exchange nothing`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().write("x", "from a")
        pairing.b.snapshots.workspaces.getValue(pairing.wb.folder).log = FakeLog(pairing.a.id, { pairing.world.nowMs })
        val workspace = pairing.b.engine.syncNow().single().workspaces.single()
        assertEquals(SyncAction.FAILED, workspace.action)
        assertTrue(pairing.logB().content().isEmpty())
    }

    @Test
    fun `devices with different formats exchange nothing`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().write("x", "from a")
        pairing.a.snapshots.workspaces.getValue(pairing.wa.folder).format = "9999"
        val workspace = pairing.b.engine.syncNow().single().workspaces.single()
        assertEquals(SyncAction.FAILED, workspace.action)
        assertNull(pairing.logB().content()["x"])
    }

    @Test
    fun `an exchange that cannot be applied whole is reported`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().write("x", "from a")
        pairing.logB().incomplete = true
        val workspace = pairing.b.engine.syncNow().single().workspaces.single()
        assertEquals(SyncAction.FAILED, workspace.action)
        assertNotNull(workspace.message)
    }

    @Test
    fun `every workspace of a device reaches the other without anything being chosen`() = runTest {
        val pairing = Pairing(this).paired()
        val extra = pairing.a.catalog.add("Law")
        pairing.a.snapshots.workspaces.getValue(extra.folder).log.write("l", "law data")
        val mine = pairing.b.catalog.add("Math")
        pairing.b.snapshots.workspaces.getValue(mine.folder).log.write("m", "math data")
        pairing.b.engine.syncNow()
        runCurrent()
        val received = pairing.b.catalog.list().first { it.name == "Law" }
        assertEquals(mapOf("l" to "law data"), pairing.b.snapshots.workspaces.getValue(received.folder).log.content())
        // The other device is asked to come and take what it lacks, and takes it.
        val sent = pairing.a.catalog.list().first { it.name == "Math" }
        assertEquals(mapOf("m" to "math data"), pairing.a.snapshots.workspaces.getValue(sent.folder).log.content())
    }

    @Test
    fun `a workspace deleted on one device is deleted on the other, which keeps a backup of it first`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.nowMs += 1
        pairing.a.catalog.remove(pairing.wa)
        val outcome = pairing.b.engine.syncNow().single()
        runCurrent()
        assertEquals(listOf("Study"), pairing.b.catalog.deleted)
        assertEquals(listOf(SyncAction.DELETED), pairing.actionsOfB(outcome))
        val line = pairing.b.engine.history().entries.first { it.syncId == SYNC_ID }
        assertTrue(line.reason.orEmpty().contains("deleted-workspaces/Study.zip"), "$line")
        assertTrue(pairing.a.catalog.list().none { it.name == "Study" }, "it does not come back")
    }

    @Test
    fun `the device that deletes a workspace and starts the exchange deletes it on the other too`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.nowMs += 1
        pairing.b.catalog.remove(pairing.wb)
        pairing.b.engine.syncNow()
        runCurrent()
        assertEquals(listOf("Study"), pairing.a.catalog.deleted)
        assertTrue(pairing.b.catalog.list().isEmpty(), "it is not copied back")
    }

    @Test
    fun `a workspace whose backup cannot be made stays, and does not come back where it was deleted`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.nowMs += 1
        pairing.a.catalog.remove(pairing.wa)
        pairing.b.catalog.backupFails = true
        pairing.b.engine.syncNow()
        runCurrent()
        assertEquals(listOf("Study"), pairing.b.catalog.list().map { it.name })
        assertTrue(pairing.a.catalog.list().isEmpty())
    }

    @Test
    fun `a deleted workspace brought back from a backup goes to the other device again`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.nowMs += 1
        pairing.a.catalog.remove(pairing.wa)
        pairing.b.engine.syncNow()
        pairing.world.nowMs += 1
        val restored = pairing.a.catalog.add("Study")
        pairing.a.snapshots.workspaces.getValue(restored.folder).apply {
            syncId = SYNC_ID
            log.write("back", "from the backup")
        }
        pairing.b.engine.syncNow()
        runCurrent()
        val again = pairing.b.catalog.list().single()
        assertEquals("from the backup", pairing.b.snapshots.workspaces.getValue(again.folder).log.content()["back"])
    }

    @Test
    fun `a failed exchange leaves its reason on the device until one works`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().write("x", "v1")
        pairing.logB().failure = SyncException(SyncErrorCode.FOLDER_NOT_CLAIMED, "not claimed")
        pairing.b.engine.syncNow()
        val problem = pairing.b.engine.status.value.devices.single().problem
        assertEquals("Study: not claimed", problem?.message)
        assertEquals(pairing.world.nowMs, problem?.atMs)
        pairing.logB().failure = null
        pairing.b.engine.syncNow()
        assertNull(pairing.b.engine.status.value.devices.single().problem)
        assertEquals("v1", pairing.logB().content()["x"])
    }

    @Test
    fun `a failure of the exchange the other device asked for is not lost`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logB().write("y", "from b")
        pairing.logA().failure = SyncException(SyncErrorCode.WRITER_ACTIVE, "busy")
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
    fun `a device that cannot be reached is a problem of that device only`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.world.unreachable = true
        val outcome = pairing.b.engine.syncNow().single()
        assertNotNull(outcome.problem)
        assertTrue(outcome.workspaces.isEmpty())
    }

    @Test
    fun `forgetting a device removes it`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.b.engine.forget(pairing.a.id)
        assertTrue(pairing.b.state.paired().isEmpty())
        assertTrue(pairing.b.engine.syncNow().isEmpty())
    }

    @Test
    fun `finding a paired device syncs it once, not again within half a minute`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.logA().write("x", "v1")
        val found = DiscoveredPeer(pairing.a.id, "Device a", PeerAddress(pairing.a.host, 4001))
        runCurrent()
        pairing.b.discovery.flow.emit(found)
        runCurrent()
        assertEquals("v1", pairing.logB().content()["x"])
        pairing.world.nowMs += 1
        pairing.logA().write("x", "v2")
        pairing.b.discovery.flow.emit(found)
        runCurrent()
        assertEquals("v1", pairing.logB().content()["x"])
        pairing.world.nowMs += 31_000
        pairing.b.discovery.flow.emit(found)
        runCurrent()
        assertEquals("v2", pairing.logB().content()["x"])
    }

    @Test
    fun `an address typed by hand is kept only for the device with that certificate`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.b.engine.setAddress(pairing.a.id, pairing.a.host, 4001)
        assertEquals(PeerAddress(pairing.a.host, 4001), pairing.b.state.paired().single().address)
        assertFailsWith<PeerUnreachableException> { pairing.b.engine.setAddress(pairing.a.id, "10.9.9.9", 1) }
    }

    @Test
    fun `workspaces get a sync id once`() = runTest {
        val pairing = Pairing(this).paired()
        val extra = pairing.a.catalog.add("Law")
        val first = pairing.a.engine.syncIdOf(extra.id)
        assertEquals(first, pairing.a.engine.syncIdOf(extra.id))
    }
}
