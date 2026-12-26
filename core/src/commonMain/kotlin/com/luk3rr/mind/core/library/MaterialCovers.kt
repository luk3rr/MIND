/*
 * Filename: MaterialCovers.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.acervo.coverName
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.safeScale
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.sync.FileStat
import kotlinx.coroutines.CancellationException

/** Pixels per point of a kept cover: about 450 pixels wide for an A4 page. */
private const val COVER_SCALE = 0.75

private val PNG_START = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
private val PNG_END = byteArrayOf(73, 69, 78, 68, -82, 66, 96, -126)

/** Whether the bytes are a PNG file from its start to its end, so a file cut short is not taken for a cover. */
internal fun isWholePng(bytes: ByteArray): Boolean = bytes.size > PNG_START.size + PNG_END.size &&
    bytes.copyOf(PNG_START.size).contentEquals(PNG_START) &&
    bytes.copyOfRange(bytes.size - PNG_END.size, bytes.size).contentEquals(PNG_END)

/** The kept covers of the materials of one workspace. They are made again when missing, so nothing else copies them. */
interface CoverFiles {
    /** The size and date of the original at [path], or `null` when it is not there. */
    suspend fun stat(path: String): FileStat?

    suspend fun read(name: String): ByteArray?

    suspend fun save(name: String, bytes: ByteArray)

    suspend fun names(): List<String>

    suspend fun delete(name: String)
}

/**
 * The first page of the PDF of a material as its cover, drawn once and kept in a file named after the material and
 * the state of the original, so a PDF that changed gets another one.
 */
internal class MaterialCovers(
    private val stores: OpenWorkspaces,
    private val resolve: suspend (workspaceId: Int, storedPath: String) -> String?,
    private val documents: PdfDocuments?,
    private val files: (folder: String) -> CoverFiles?,
) {
    private val tidied = mutableSetOf<String>()

    /** The PNG of the cover, or `null` when the material has none to show; [redraw] ignores the kept one. */
    suspend fun cover(workspaceId: Int, materialId: Int, redraw: Boolean): Result<ByteArray?> =
        stores.reading(workspaceId) { store ->
            Result.Ok(store.material(materialId)?.let { picture(workspaceId, store, it, redraw) })
        }

    /** Removes the covers of a material that is gone. */
    suspend fun forget(workspaceId: Int, materialUid: String) {
        val kept = stores.folderOf(workspaceId)?.let(files) ?: return
        quietly { deleteOf(kept, materialUid, except = null) }
    }

    private suspend fun picture(
        workspaceId: Int,
        store: WorkspaceStore,
        material: MaterialRow,
        redraw: Boolean,
    ): ByteArray? {
        val engine = documents
        val path = if (material.kind == "pdf" && material.status == "indexed" && engine != null) {
            resolve(workspaceId, material.storedPath)
        } else {
            null
        }
        if (engine == null || path == null) return null
        val kept = stores.folderOf(workspaceId)?.let(files)
        val uid = store.materialUid(material.id)
        if (kept == null || uid == null) return draw(engine, path)
        // A folder the app may not write to is only read: covers are drawn again each time.
        val writable = stores[workspaceId]?.writable == true
        if (writable) quietly { tidy(workspaceId, store, kept) }
        val stat = kept.stat(path) ?: return null
        val name = coverName(uid, stat.size, stat.modifiedMs, "png")
        val saved = if (redraw) null else quietly { kept.read(name) }?.takeIf(::isWholePng)
        return saved ?: draw(engine, path)?.also { drawn ->
            if (writable) {
                quietly {
                    kept.save(name, drawn)
                    deleteOf(kept, uid, except = name)
                }
            }
        }
    }

    /** Once in a run for each workspace: the covers of materials removed elsewhere, as by a synchronization. */
    private suspend fun tidy(workspaceId: Int, store: WorkspaceStore, kept: CoverFiles) {
        val folder = stores.folderOf(workspaceId) ?: return
        if (!tidied.add(folder)) return
        val names = kept.names()
        if (names.isEmpty()) return
        val alive = store.materials().mapNotNull { store.materialUid(it.id) }.toSet()
        names.filter { it.substringBeforeLast('-').substringBeforeLast('-') !in alive }.forEach { kept.delete(it) }
    }

    private suspend fun deleteOf(kept: CoverFiles, uid: String, except: String?) {
        kept.names().filter { it != except && it.startsWith("$uid-") }.forEach { kept.delete(it) }
    }

    /** `null` for a PDF that cannot be drawn: protected, broken or too large for the memory there is. */
    private suspend fun draw(engine: PdfDocuments, path: String): ByteArray? = try {
        engine.pageSizes(path).firstOrNull()?.let { size ->
            engine.draw(path, 1, safeScale(COVER_SCALE, size.width * size.height)).png
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception) {
        null
    } catch (@Suppress("SwallowedException") failure: OutOfMemoryError) {
        null
    } finally {
        engine.release(path)
    }

    /** A cover is never worth an error: a cache that cannot be read or written is as one that is not there. */
    private suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception) {
        null
    }
}
