/*
 * Filename: DataChangedTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DataChangedTest {
    @Test
    fun `an exchange that brought rows says which workspace and which kinds changed`() = runTest {
        val pairing = Pairing(this).paired()
        val seen = mutableListOf<DataChanged>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            pairing.b.engine.dataChanged.collect { seen += it }
        }
        pairing.logA().write("card-1", "new")

        pairing.b.engine.syncNow()
        runCurrent()

        val change = seen.single()
        assertEquals(SYNC_ID, change.syncId)
        assertEquals(pairing.wb.id, change.workspaceId)
        assertEquals(setOf("item"), change.entities)
        assertEquals(setOf("card-1"), change.itemUids)
    }

    @Test
    fun `an exchange with nothing new says nothing`() = runTest {
        val pairing = Pairing(this).paired()
        val seen = mutableListOf<DataChanged>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            pairing.b.engine.dataChanged.collect { seen += it }
        }

        pairing.b.engine.syncNow()
        runCurrent()

        assertTrue(seen.isEmpty(), "$seen")
    }

    @Test
    fun `the planning has no workspace`() = runTest {
        val pairing = Pairing(this).paired()
        val seen = mutableListOf<DataChanged>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            pairing.b.engine.dataChanged.collect { seen += it }
        }
        pairing.a.planning.write("task", "plan")

        pairing.b.engine.syncNow()
        runCurrent()

        val change = seen.single { it.syncId == PLANNING_SYNC_ID }
        assertEquals(null, change.workspaceId)
    }
}
