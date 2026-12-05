/*
 * Filename: Cleanup.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CancellationException

/** Drops the text of what was deleted once every device a workspace goes to has the deletion. */
internal class Cleanup(private val state: SyncState, private val catalog: WorkspaceCatalog) {
    /** [deviceId] was just seen holding the log [logId] of [workspace]. */
    suspend fun after(deviceId: String, workspace: LocalWorkspace, syncId: String, logId: String) {
        try {
            state.setLog(deviceId, syncId, logId)
            val logs = state.linkedLogs(syncId)
            val known = logs.filterNotNull()
            if (known.isNotEmpty() && known.size == logs.size) catalog.exchanging(workspace) { it.empty(known) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            // Nothing depends on it: the next exchange tries again.
        }
    }
}
