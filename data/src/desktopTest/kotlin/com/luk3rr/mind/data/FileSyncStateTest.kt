/*
 * Filename: FileSyncStateTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.PairedDevice
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.SyncProblem
import com.luk3rr.mind.core.sync.WorkspacePresence
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileSyncStateTest {
    private fun state() = FileSyncState(scratchFolder("mind-state-").path)

    @Test
    fun theLogOfEachCopySurvivesAndGoesWithTheDevice() = runBlocking {
        val dir = scratchFolder("mind-state-")
        try {
            val state = FileSyncState(dir.path)
            state.save(PairedDevice("tablet", "Tablet", "t".repeat(64)))
            state.save(PairedDevice("phone", "Phone", "p".repeat(64)))
            state.setLog("tablet", "sync-1", "log-t")
            assertEquals(setOf("log-t", null), FileSyncState(dir.path).linkedLogs("sync-1").toSet())
            state.forget("phone")
            assertEquals(listOf<String?>("log-t"), state.linkedLogs("sync-1"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun theWorkspacesSeenAndDeletedSurvive() = runBlocking {
        val dir = scratchFolder("mind-state-")
        try {
            val presence = WorkspacePresence(seen = mapOf("sync-1" to 10L), deleted = mapOf("sync-2" to 20L))
            FileSyncState(dir.path).savePresence(presence)
            assertEquals(presence, FileSyncState(dir.path).presence())
        } finally {
            dir.deleteRecursively()
        }
    }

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
    fun thePauseSurvivesARestartAndIsNotTurnedOnByDefault() = runBlocking {
        val dir = scratchFolder("mind-state-")
        try {
            assertFalse(FileSyncState(dir.path).paused())
            FileSyncState(dir.path).setPaused(true)
            assertTrue(FileSyncState(dir.path).paused())
            FileSyncState(dir.path).setEnabled(true)
            assertTrue(FileSyncState(dir.path).paused(), "turning synchronization on does not resume it")
            FileSyncState(dir.path).setPaused(false)
            assertFalse(FileSyncState(dir.path).paused())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aStateWrittenWithConflictsIsStillRead() = runBlocking {
        val dir = scratchFolder("mind-state-")
        File(dir, "sync").mkdirs()
        File(dir, "sync/state.json").writeText("{\"enabled\":true,\"conflicts\":[{\"deviceId\":\"tablet\"}]}")
        assertTrue(FileSyncState(dir.path).enabled())
    }
}
