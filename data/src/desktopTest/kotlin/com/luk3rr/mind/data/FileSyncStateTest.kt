/*
 * Filename: FileSyncStateTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.PairedDevice
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.PendingConflict
import com.luk3rr.mind.core.sync.SyncProblem
import com.luk3rr.mind.core.sync.SyncSummary
import com.luk3rr.mind.core.sync.VersionVector
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileSyncStateTest {
    private fun state() = FileSyncState(Files.createTempDirectory("mind-state-").toFile().path)

    @Test
    fun theProblemOfADeviceSurvivesAndIsClearedWithTheNextGoodExchange() = runBlocking {
        val state = state()
        val device = PairedDevice("tablet", "Tablet", "f".repeat(64), PeerAddress("10.0.0.2", 47653), 5L)
        state.save(device.copy(problem = SyncProblem("Study: busy", 9L)))
        assertEquals(SyncProblem("Study: busy", 9L), state.paired().single().problem)
        state.save(device)
        assertNull(state.paired().single().problem)
        assertEquals(device, state.paired().single())
    }

    @Test
    fun aConflictKeepsTheSummariesOfBothSides() = runBlocking {
        val state = state()
        val conflict = PendingConflict(
            "tablet",
            "sync-1",
            "Study",
            VersionVector(mapOf("a" to 2L)),
            VersionVector(mapOf("b" to 1L)),
            7L,
            SyncSummary(120, 30, 340),
            SyncSummary(118, 30, 352),
        )
        state.saveConflict(conflict)
        assertEquals(conflict, state.conflicts().single())
        state.saveConflict(conflict.copy(localSummary = null, remoteSummary = null))
        assertNull(state.conflicts().single().localSummary)
    }
}
