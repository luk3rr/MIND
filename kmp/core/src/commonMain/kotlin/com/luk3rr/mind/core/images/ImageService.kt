/*
 * Filename: images/ImageService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.images

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImageData
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.ImagePutOutput
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.core.contract.ImageStats
import com.luk3rr.mind.core.contract.ImageSweepOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StoredImageInfo
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.ImageFile
import com.luk3rr.mind.core.store.ImageFiles
import com.luk3rr.mind.core.store.ImageRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64

/** A file this young is never removed by a sweep: the person may have attached it to an item still being edited. */
const val SWEEP_GRACE_MS = 60 * 60 * 1000L

private val IMAGE_FILE = Regex("^([0-9a-f]{64})\\.(png|jpg|gif|webp)$")
private val SAFE_EXTENSION = Regex("^(png|jpg|gif|webp)$")
private const val NOT_FOUND = "A imagem não foi encontrada."

private val FAILURES = mapOf(
    ProbeFailure.UNSUPPORTED to (
        ErrorCode.IMAGE_UNSUPPORTED to "Este formato de imagem não é aceito. Use PNG, JPEG, WebP ou GIF."
        ),
    ProbeFailure.CORRUPT to (ErrorCode.IMAGE_CORRUPT to "Não foi possível ler esta imagem."),
    ProbeFailure.TOO_LARGE to (ErrorCode.IMAGE_TOO_LARGE to "A imagem é grande demais para ser anexada."),
)

/**
 * Stores the pictures of items: validates them by their bytes, names each file by its hash (so the same picture is kept
 * once) and reads them back. The folder of a workspace is reached through [filesOf].
 */
class ImageService(private val filesOf: suspend (workspaceId: Int) -> ImageFiles?, private val nowMs: () -> Long) {
    private suspend fun files(workspaceId: Int): ImageFiles =
        checkNotNull(filesOf(workspaceId)) { "no pictures folder" }

    suspend fun get(workspaceId: Int, store: WorkspaceStore, hash: String): Result<ImageData> {
        val row = store.imageRow(hash)?.takeIf { SAFE_EXTENSION.matches(it.ext) }
        val bytes = row?.let { files(workspaceId).read("${it.hash}.${it.ext}") }
        if (row == null || bytes == null) return fail(ErrorCode.IMAGE_NOT_FOUND, NOT_FOUND)
        val dataUrl = "data:${row.mime};base64," + Base64.encode(bytes)
        return Result.Ok(ImageData(dataUrl, row.mime, row.bytes, row.width, row.height))
    }

    /** Validates and stores a picture; a large file is stored only when the person confirmed. */
    suspend fun put(store: WritableWorkspaceStore, input: ImagePutInput): Result<ImagePutOutput> {
        val bytes = input.bytes
        val probed = probeImage(bytes)
        val info = probed.info
        if (info == null) {
            val (code, message) = FAILURES.getValue(checkNotNull(probed.failure))
            return fail(code, message)
        }
        val shown = StoredImageInfo(info.format.mime, bytes.size, info.width, info.height, info.animated)
        if (bytes.size >= LARGE_IMAGE_BYTES && !input.confirmLarge) {
            return Result.Ok(ImagePutOutput(false, null, shown, "LARGE_FILE"))
        }
        val files = files(input.workspaceId)
        val hash = files.sha256Hex(bytes)
        val name = "$hash.${info.format.ext}"
        if (!files.exists(name)) files.write(name, bytes)
        val row = ImageRow(hash, info.format.ext, info.format.mime, bytes.size, info.width, info.height, info.animated)
        store.write { insertImage(row, Iso.format(nowMs())) }
        return Result.Ok(ImagePutOutput(true, ImageRef(hash), shown, null))
    }

    /** Every hash that an item points to, including the originals of adjusted pictures. */
    private suspend fun usedHashes(store: WorkspaceStore): Set<String> {
        val used = HashSet<String>()
        for (payload in store.itemPayloads()) {
            val images = Json.parseToJsonElement(payload) as? JsonObject
            used += hashesOf(images?.get("images") as? JsonObject)
        }
        return used
    }

    private suspend fun picturesIn(files: ImageFiles): List<Pair<String, ImageFile>> =
        files.list().mapNotNull { file -> IMAGE_FILE.matchEntire(file.name)?.let { it.groupValues[1] to file } }

    /** Gives a row to every picture file that has none and whose content matches its name. */
    private suspend fun reindex(workspaceId: Int, store: WritableWorkspaceStore) {
        val files = files(workspaceId)
        val known = store.allImages().map { it.hash }.toSet()
        for ((hash, file) in picturesIn(files).filter { it.first !in known }) {
            val row = rowOfFile(files, hash, file.name) ?: continue
            store.write { insertImage(row, Iso.format(nowMs())) }
        }
    }

    /** The row a picture file deserves, or `null` when its content is not a picture or does not match its name. */
    private suspend fun rowOfFile(files: ImageFiles, hash: String, name: String): ImageRow? {
        val bytes = files.read(name)
        val info = bytes?.let { probeImage(it).info }
        return if (bytes == null || info == null || files.sha256Hex(bytes) != hash) {
            null
        } else {
            ImageRow(hash, info.format.ext, info.format.mime, bytes.size, info.width, info.height, info.animated)
        }
    }

    suspend fun stats(workspaceId: Int, store: WritableWorkspaceStore): ImageStats {
        reindex(workspaceId, store)
        val used = usedHashes(store)
        val rows = store.allImages()
        val unused = rows.filter { it.hash !in used }
        return ImageStats(rows.size, rows.sumOf { it.bytes.toLong() }, unused.size, unused.sumOf { it.bytes.toLong() })
    }

    /** Removes the pictures that no item points to; files younger than [graceMs] stay. */
    suspend fun sweep(
        workspaceId: Int,
        store: WritableWorkspaceStore,
        graceMs: Long = SWEEP_GRACE_MS,
    ): ImageSweepOutput {
        reindex(workspaceId, store)
        val files = files(workspaceId)
        val used = usedHashes(store)
        val now = nowMs()
        var removed = 0
        var freed = 0L
        for ((hash, file) in picturesIn(files)) {
            if (hash in used || now - file.modifiedMs < graceMs) continue
            files.delete(file.name)
            store.write { deleteImage(hash) }
            removed += 1
            freed += file.size
        }
        // A row whose file is gone and that nothing points to has nothing left to keep.
        for (row in store.allImages()) {
            if (row.hash !in used && !files.exists("${row.hash}.${row.ext}")) store.write { deleteImage(row.hash) }
        }
        for (file in files.list()) {
            if (file.name.endsWith(".tmp") && now - file.modifiedMs >= graceMs) files.delete(file.name)
        }
        return ImageSweepOutput(removed, freed)
    }

    /** The hashes among [hashes] that have no row or no file. */
    suspend fun missing(workspaceId: Int, store: WorkspaceStore, hashes: List<String>): List<String> {
        val files = files(workspaceId)
        return hashes.filter { hash ->
            val row = store.imageRow(hash)
            row == null || !files.exists("${row.hash}.${row.ext}")
        }
    }
}
