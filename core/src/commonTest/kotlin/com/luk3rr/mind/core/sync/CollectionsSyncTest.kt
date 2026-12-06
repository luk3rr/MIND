/*
 * Filename: CollectionsSyncTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Two paired devices with no workspace in common. */
@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.pairedWithoutWorkspaces(): Pairing {
    val pairing = Pairing(this)
    pairing.a.engine.setEnabled(true)
    pairing.b.engine.setEnabled(true)
    pairing.b.engine.pair(pairing.a.engine.offerPairing().qrText)
    runCurrent()
    return pairing
}

private fun DeviceOutcome.collections() = workspaces.singleOrNull { it.syncId == COLLECTIONS_SYNC_ID }?.action

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionsSyncTest {
    @Test
    fun `the collections goes to every paired device, without anything to choose`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.a.collections.write("task", "from a")

        val outcome = pairing.b.engine.syncNow().single()
        runCurrent()

        assertEquals(SyncAction.PULLED, outcome.collections())
        assertEquals("from a", pairing.b.collections.log.content()["task"])
        val received = pairing.b.history.entries.first()
        assertEquals(COLLECTIONS_NAME to Direction.RECEIVED, received.what to received.direction)
        assertEquals(COLLECTIONS_NAME, pairing.a.history.entries.first().what)
    }

    @Test
    fun `both sides of the collections end up on both devices`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.a.collections.write("x", "from a")
        pairing.b.collections.write("y", "from b")

        pairing.b.engine.syncNow()
        runCurrent()

        assertEquals(mapOf("x" to "from a", "y" to "from b"), pairing.a.collections.log.content())
        assertEquals(pairing.a.collections.log.content(), pairing.b.collections.log.content())
    }

    @Test
    fun `a device with the only planning asks the other to take it`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.b.collections.write("y", "from b")

        val outcome = pairing.b.engine.syncNow().single()
        runCurrent()

        assertEquals(SyncAction.ASKED_PEER, outcome.collections())
        assertEquals("from b", pairing.a.collections.log.content()["y"])
    }

    @Test
    fun `without collections anywhere nothing is exchanged or made`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        val outcome = pairing.b.engine.syncNow().single()
        runCurrent()
        assertTrue(outcome.workspaces.isEmpty(), "$outcome")
        assertFalse(pairing.a.collections.exists() || pairing.b.collections.exists())
    }

    @Test
    fun `another format of the collections is refused with nothing changed`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.a.collections.write("x", "from a")
        pairing.b.collections.revision = "0000"

        val outcome = pairing.b.engine.syncNow().single()

        assertEquals(SyncAction.FAILED, outcome.collections())
        assertTrue(pairing.b.collections.log.content().isEmpty())
    }

    @Test
    fun `the collections and the planning travel together, each in its own line of the history`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.a.collections.write("c", "Concurso")
        pairing.a.planning.write("t", "plan it")

        pairing.b.engine.syncNow()
        runCurrent()

        assertEquals("Concurso", pairing.b.collections.log.content()["c"])
        assertEquals("plan it", pairing.b.planning.log.content()["t"])
        val names = pairing.b.history.entries.map { it.what }.toSet()
        assertEquals(setOf(COLLECTIONS_NAME, PLANNING_NAME), names)
    }

    @Test
    fun `a device with the old protocol is refused and nothing is changed`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.a.collections.write("c", "Concurso")
        pairing.a.protocol = SYNC_PROTOCOL - 1

        val outcome = pairing.b.engine.syncNow().single()

        assertEquals(SyncErrorCode.PROTOCOL_VERSION, outcome.refusal)
        assertTrue(pairing.b.collections.log.content().isEmpty())
    }
}
