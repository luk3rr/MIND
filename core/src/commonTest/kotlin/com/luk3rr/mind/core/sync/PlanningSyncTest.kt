/*
 * Filename: PlanningSyncTest.kt
 * Created on: December 5, 2026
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

private fun DeviceOutcome.planning() = workspaces.singleOrNull { it.syncId == PLANNING_SYNC_ID }?.action

@OptIn(ExperimentalCoroutinesApi::class)
class PlanningSyncTest {
    @Test
    fun `the planning goes to every paired device, without anything to choose`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.a.planning.write("task", "from a")

        val outcome = pairing.b.engine.syncNow().single()
        runCurrent()

        assertEquals(SyncAction.PULLED, outcome.planning())
        assertEquals("from a", pairing.b.planning.log.content()["task"])
        val received = pairing.b.history.entries.first()
        assertEquals(PLANNING_NAME to Direction.RECEIVED, received.what to received.direction)
        assertEquals(PLANNING_NAME, pairing.a.history.entries.first().what)
    }

    @Test
    fun `both sides of the planning end up on both devices`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.a.planning.write("x", "from a")
        pairing.b.planning.write("y", "from b")

        pairing.b.engine.syncNow()
        runCurrent()

        assertEquals(mapOf("x" to "from a", "y" to "from b"), pairing.a.planning.log.content())
        assertEquals(pairing.a.planning.log.content(), pairing.b.planning.log.content())
    }

    @Test
    fun `a device with the only planning asks the other to take it`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.b.planning.write("y", "from b")

        val outcome = pairing.b.engine.syncNow().single()
        runCurrent()

        assertEquals(SyncAction.ASKED_PEER, outcome.planning())
        assertEquals("from b", pairing.a.planning.log.content()["y"])
    }

    @Test
    fun `without a planning anywhere nothing is exchanged or made`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        val outcome = pairing.b.engine.syncNow().single()
        runCurrent()
        assertTrue(outcome.workspaces.isEmpty(), "$outcome")
        assertFalse(pairing.a.planning.exists() || pairing.b.planning.exists())
    }

    @Test
    fun `a planning that cannot be written is left out and does not stop the rest`() = runTest {
        val pairing = Pairing(this).paired()
        pairing.a.planning.write("x", "from a")
        pairing.a.planning.failure = SyncException(SyncErrorCode.FOLDER_NOT_CLAIMED, "somente leitura")
        pairing.logA().write("z", "card")

        pairing.b.engine.syncNow()
        runCurrent()

        assertEquals("card", pairing.logB().content()["z"])
        assertTrue(pairing.b.planning.log.content().isEmpty())
    }

    @Test
    fun `another format of the planning is refused with nothing changed`() = runTest {
        val pairing = pairedWithoutWorkspaces()
        pairing.a.planning.write("x", "from a")
        pairing.b.planning.revision = "0001"

        val outcome = pairing.b.engine.syncNow().single()

        assertEquals(SyncAction.FAILED, outcome.planning())
        assertTrue(pairing.b.planning.log.content().isEmpty())
    }
}
