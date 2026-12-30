/*
 * Filename: LibraryApi.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ChunkInfo
import com.luk3rr.mind.core.contract.ChunkLabelInput
import com.luk3rr.mind.core.contract.ChunkPage
import com.luk3rr.mind.core.contract.ChunksInput
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialReadInput
import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.MaterialSubjectInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.MissingOriginals
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SearchInput
import com.luk3rr.mind.core.contract.SearchOutput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.library.LibraryService
import com.luk3rr.mind.core.library.MaterialCovers
import com.luk3rr.mind.core.library.OriginalFiles

/**
 * The library channels: `material:list`, `rename`, `setSubject`, `setRead`, `setChunkLabel`, `delete`, `chunks` and
 * `search`.
 */
interface LibraryApi {
    suspend fun list(input: WorkspaceOnlyInput): Result<MaterialList>

    suspend fun rename(input: MaterialRenameInput): Result<MaterialView>

    suspend fun setSubject(input: MaterialSubjectInput): Result<MaterialView>

    /** Marks a PDF material as read, or as not read. */
    suspend fun setRead(input: MaterialReadInput): Result<MaterialView> =
        fail(ErrorCode.UNSUPPORTED_FILE, "Não é possível marcar materiais neste aparelho.")

    suspend fun setChunkLabel(input: ChunkLabelInput): Result<ChunkInfo>

    suspend fun delete(input: MaterialIdInput): Result<EmptyOutput>

    suspend fun chunks(input: ChunksInput): Result<ChunkPage>

    suspend fun search(input: SearchInput): Result<SearchOutput>

    /**
     * The cover of a material as PNG bytes, kept between runs, or `null` when it has none; [redraw] makes it again,
     * for a kept one that could not be shown.
     */
    suspend fun cover(input: MaterialIdInput, redraw: Boolean = false): Result<ByteArray?> = Result.Ok(null)

    /** Whether the original files can be opened on this device. */
    val opensOriginals: Boolean get() = false

    /** The materials whose original file is not on this device, as when it has not arrived from another one yet. */
    suspend fun missingOriginals(input: WorkspaceOnlyInput): Result<MissingOriginals> =
        Result.Ok(MissingOriginals(emptyList()))

    /** Opens the original file of a material in the application of the system. */
    suspend fun openOriginal(input: MaterialIdInput): Result<EmptyOutput> =
        fail(ErrorCode.OPEN_FAILED, "Não é possível abrir arquivos neste aparelho.")
}

/** The library channels over the open workspaces. */
internal class LibraryApiImpl(
    private val stores: OpenWorkspaces,
    private val originals: OriginalFiles,
    private val covers: MaterialCovers,
    private val onFilesDeleted: suspend (workspaceId: Int, storedPath: String) -> Unit,
) : LibraryApi {
    private val library = LibraryService()

    override suspend fun cover(input: MaterialIdInput, redraw: Boolean) =
        covers.cover(input.workspaceId, input.id, redraw)

    override val opensOriginals: Boolean get() = originals.available

    override suspend fun openOriginal(input: MaterialIdInput) = originals.open(input)

    override suspend fun missingOriginals(input: WorkspaceOnlyInput) = originals.missing(input.workspaceId)

    override suspend fun list(input: WorkspaceOnlyInput): Result<MaterialList> =
        stores.reading(input.workspaceId) { Result.Ok(library.list(it)) }

    override suspend fun rename(input: MaterialRenameInput): Result<MaterialView> =
        stores.writing(input.workspaceId) { library.rename(it, input.id, input.title) }

    override suspend fun setSubject(input: MaterialSubjectInput): Result<MaterialView> =
        stores.writing(input.workspaceId) { library.setSubject(it, input.id, input.subject) }

    override suspend fun setRead(input: MaterialReadInput): Result<MaterialView> =
        stores.writing(input.workspaceId) { library.setRead(it, input.id, input.read) }

    override suspend fun setChunkLabel(input: ChunkLabelInput): Result<ChunkInfo> =
        stores.writing(input.workspaceId) { library.setChunkLabel(it, input) }

    override suspend fun delete(input: MaterialIdInput): Result<EmptyOutput> =
        stores.writing(input.workspaceId) { store ->
            val stored = store.material(input.id)?.storedPath
            val uid = store.materialUid(input.id)
            library.delete(store, input.id).also {
                if (it is Result.Ok) {
                    uid?.let { gone -> covers.forget(input.workspaceId, gone) }
                    stored?.let { path -> onFilesDeleted(input.workspaceId, path) }
                }
            }
        }

    override suspend fun chunks(input: ChunksInput): Result<ChunkPage> =
        stores.reading(input.workspaceId) { library.chunks(it, input) }

    override suspend fun search(input: SearchInput): Result<SearchOutput> =
        stores.reading(input.workspaceId) { library.search(it, input) }
}
