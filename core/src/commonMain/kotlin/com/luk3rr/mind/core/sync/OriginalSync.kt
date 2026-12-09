/*
 * Filename: OriginalSync.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The key of the original of the material [materialId] of the workspace [workspaceId] in the queue of files. */
fun originalKey(workspaceId: Int, materialId: Int): String = "$workspaceId/$materialId"

/** A paired device the originals may come from, in the order they are tried. */
internal class OriginalPeer(val deviceId: String, val name: String)

/**
 * Compares the materials of each workspace with the files of this device and sets the queue of [transfers] from it:
 * the original of a live material that is missing here, or differs from its row, is fetched from the paired devices;
 * the one of a deleted material is removed; a download no material wants any more is thrown away. Nothing is kept
 * about the queue: the next comparison sets it again from the databases, the files and the downloads on disk.
 */
internal class OriginalSync(
    private val catalog: WorkspaceCatalog,
    private val files: OriginalFiles,
    val transfers: FileTransfers,
    /** Reads the file [hash] of [syncId] from a device, from its byte `from` on; failures are exceptions. */
    private val read: suspend (deviceId: String, syncId: String, hash: String, from: Long, sink: ByteSink) -> Unit,
) {
    private val gate = Mutex()
    private val groups = mutableSetOf<String>()

    val status: StateFlow<FilesStatus> get() = transfers.status

    /**
     * Sets the queue of every workspace in [linked] (the workspaces of this device), with [peers] as the devices to
     * fetch from, in order; the queue of a workspace that is no longer here is emptied.
     */
    suspend fun reconcile(linked: List<LinkedWorkspace>, peers: List<OriginalPeer>) = gate.withLock {
        for (workspace in linked) {
            try {
                transfers.put(workspace.syncId, wanted(workspace, peers))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
                // A workspace that cannot be read now is compared again on the next exchange.
            }
        }
        val here = linked.map { it.syncId }.toSet()
        (groups - here).forEach { transfers.put(it, emptyList()) }
        groups.clear()
        groups += here
    }

    /** What the workspace lacks; on the way, removes the originals of deleted materials and the stray downloads. */
    private suspend fun wanted(linked: LinkedWorkspace, peers: List<OriginalPeer>): List<FileJob> {
        val workspace = linked.workspace
        val (rows, cache) = catalog.exchanging(workspace) { it.originals() to it.cachedOriginals() }
        val live = rows.filter { !it.deleted && isOriginalPath(it.storedPath) }
        val kept = live.mapNotNull { originalRemoval(it.storedPath) }.toSet()
        rows.filter { it.deleted && originalRemoval(it.storedPath) !in kept }.forEach { row ->
            if (files.stat(workspace.folder, row.storedPath) != null) files.remove(workspace.folder, row.storedPath)
        }
        val jobs = live.filter { it.sha256 != null && it.size != null && !matches(workspace, it, cache) }.map { row ->
            val hash = checkNotNull(row.sha256)
            val size = checkNotNull(row.size)
            FileJob(
                key = originalKey(workspace.id, row.materialId),
                group = linked.syncId,
                label = row.title,
                hash = hash,
                size = size,
                sources = peers.map { peer ->
                    FileSource(peer.deviceId, peer.name) { from, sink ->
                        read(peer.deviceId, linked.syncId, hash, from, sink)
                    }
                },
                target = OriginalTarget(catalog, workspace, files, row.storedPath, hash, size),
                place = workspace.name,
            )
        }
        val hashes = jobs.map { it.hash }.toSet()
        files.parts(workspace.folder).filter { it !in hashes }.forEach { files.discardPart(workspace.folder, it) }
        return jobs
    }

    /**
     * Whether the file here is the version of [row]: same size and, by the cache while the file is unchanged, the same
     * hash. A file the cache does not know is read once and kept in the cache.
     */
    private suspend fun matches(
        workspace: LocalWorkspace,
        row: OriginalRow,
        cache: Map<String, CachedOriginal>,
    ): Boolean {
        val stat = files.stat(workspace.folder, row.storedPath) ?: return false
        if (stat.size != row.size) return false
        val cached = cache[row.storedPath]?.takeIf { it.size == stat.size && it.modifiedMs == stat.modifiedMs }
        val hash = cached?.sha256 ?: files.hash(workspace.folder, row.storedPath).also { hash ->
            catalog.exchanging(workspace) {
                it.cacheOriginal(CachedOriginal(row.storedPath, hash, stat.size, stat.modifiedMs))
            }
        }
        return hash == row.sha256
    }
}
