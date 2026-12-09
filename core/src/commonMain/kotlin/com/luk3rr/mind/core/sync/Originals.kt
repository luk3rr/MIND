/*
 * Filename: Originals.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** The size and last modification of a file. */
data class FileStat(val size: Long, val modifiedMs: Long)

private val STORED_PATH = Regex("^files/(?:([A-Za-z0-9_-]{1,64})/)?([^/\\\\]{1,255})$")
private val RESERVED_NAMES = setOf("images", ".incoming", ".", "..")

/**
 * Whether [storedPath] has the shape of the place of a material's original inside a workspace folder:
 * `files/<folder>/<name>` (or `files/<name>`, as older versions stored them), with no way out of it. A path that came
 * from another device is written or deleted only when it passes (docs/sync-protocol.md, section 7).
 */
fun isOriginalPath(storedPath: String): Boolean {
    val match = STORED_PATH.matchEntire(storedPath) ?: return false
    val folder = match.groupValues[1]
    val name = match.groupValues[2]
    return folder !in RESERVED_NAMES && name !in RESERVED_NAMES && name.isNotBlank()
}

/**
 * What deleting the original at [storedPath] removes, relative to the workspace folder: the folder of its own
 * (`files/<folder>`), or the file alone when it sits right in `files/`; `null` when the path is not an original's.
 */
fun originalRemoval(storedPath: String): String? = when {
    !isOriginalPath(storedPath) -> null
    storedPath.count { it == '/' } == 2 -> storedPath.substringBeforeLast('/')
    else -> storedPath
}

/** The original files of the materials in the workspace folders of this device. Failures are exceptions. */
interface OriginalFiles {
    /** The size and date of the original at [storedPath], or `null` when it is not there or the path is not valid. */
    suspend fun stat(folder: String, storedPath: String): FileStat?

    /** The SHA-256 of the original at [storedPath], in lowercase hexadecimal, read in pieces. */
    suspend fun hash(folder: String, storedPath: String): String
}

/** The originals of a device without files, as in tests of the exchange of rows only. */
object NoOriginalFiles : OriginalFiles {
    override suspend fun stat(folder: String, storedPath: String): FileStat? = null

    override suspend fun hash(folder: String, storedPath: String): String = error("no original files here")
}

/** Keeps the hash and size of the originals in the rows of the materials. */
internal class Originals(private val catalog: WorkspaceCatalog, private val files: OriginalFiles) {
    /**
     * Gives every live material whose row has no hash yet, and whose original is on this device, the hash and size of
     * that file, as changes of this device; answers how many rows changed. A file is read only when its size or date
     * differ from what the cache of this device holds. A row that already has a hash is left alone: when the file here
     * differs, it is the file that is old.
     */
    suspend fun fill(workspace: LocalWorkspace): Int {
        val (rows, cache) = catalog.exchanging(workspace) { it.originals() to it.cachedOriginals() }
        var changed = 0
        for (row in rows.filter { !it.deleted && it.sha256 == null && isOriginalPath(it.storedPath) }) {
            val stat = files.stat(workspace.folder, row.storedPath) ?: continue
            val hash = hashOf(workspace, row.storedPath, stat, cache)
            if (catalog.exchanging(workspace) { it.setOriginal(row.uid, row.storedPath, hash, stat.size) }) changed++
        }
        return changed
    }

    /** The hash of a file here, from the cache while its size and date are the same, else read and kept. */
    private suspend fun hashOf(
        workspace: LocalWorkspace,
        storedPath: String,
        stat: FileStat,
        cache: Map<String, CachedOriginal>,
    ): String {
        cache[storedPath]?.takeIf { it.size == stat.size && it.modifiedMs == stat.modifiedMs }?.let { return it.sha256 }
        val hash = files.hash(workspace.folder, storedPath)
        catalog.exchanging(workspace) { it.cacheOriginal(CachedOriginal(storedPath, hash, stat.size, stat.modifiedMs)) }
        return hash
    }
}
