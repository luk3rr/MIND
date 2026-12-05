/*
 * Filename: FileSyncHistory.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.HistoryEntry
import com.luk3rr.mind.core.sync.HistoryStore
import com.luk3rr.mind.core.sync.SyncJson
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

private val ENTRIES = ListSerializer(HistoryEntry.serializer())

/**
 * The history of the exchanges of this device, in `<dataDir>/sync/history.json`: outside the databases, so it never
 * travels. A file that cannot be read is left as it is until the next exchange, which starts it again.
 */
class FileSyncHistory(dataDir: String) : HistoryStore {
    private val file = File(dataDir, "sync/history.json")
    private val lock = Mutex()

    private fun stored(): List<HistoryEntry> =
        readTextOrNull(file.path)?.let { SyncJson.decodeFromString(ENTRIES, it) }.orEmpty()

    override suspend fun read(): List<HistoryEntry> = lock.withLock { stored() }

    override suspend fun update(change: (List<HistoryEntry>) -> List<HistoryEntry>) = lock.withLock {
        val current = runCatching { stored() }.getOrDefault(emptyList())
        val next = change(current)
        if (next != current) writeTextAtomically(file.path, SyncJson.encodeToString(ENTRIES, next))
    }
}
