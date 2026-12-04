/*
 * Filename: ImportApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ImportCommitInput
import com.luk3rr.mind.core.contract.ImportDiscardInput
import com.luk3rr.mind.core.contract.ImportOutcome
import com.luk3rr.mind.core.contract.ImportPreview
import com.luk3rr.mind.core.contract.ImportRowsInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RowFilter
import com.luk3rr.mind.core.contract.RowPage
import com.luk3rr.mind.core.contract.RowStatus
import com.luk3rr.mind.core.importing.ImportKind
import com.luk3rr.mind.core.importing.ImportService
import com.luk3rr.mind.core.importing.TemplateFormat

/** A file the person chose to import: its name (the extension says the format) and its bytes. */
class ImportFile(val workspaceId: Int, val kind: ImportKind, val fileName: String, val bytes: ByteArray)

/** The channels of the import of spreadsheets: `import:template`, `preview`, `previewRows`, `commit` and `discard`. */
interface ImportApi {
    /** The bytes of the template to fill in, in the format the person chose. */
    fun template(kind: ImportKind, format: TemplateFormat): ByteArray

    suspend fun preview(file: ImportFile): Result<ImportPreview>

    suspend fun previewRows(input: ImportRowsInput): Result<RowPage>

    suspend fun commit(input: ImportCommitInput): Result<ImportOutcome>

    suspend fun discard(input: ImportDiscardInput): Result<EmptyOutput>
}

internal class ImportApiImpl(private val stores: OpenWorkspaces, private val import: ImportService) : ImportApi {
    override fun template(kind: ImportKind, format: TemplateFormat) = import.template(kind, format)

    override suspend fun preview(file: ImportFile) = stores.reading(file.workspaceId) {
        import.preview(it, file.workspaceId, file.kind, file.fileName, file.bytes)
    }

    override suspend fun previewRows(input: ImportRowsInput) = stores.reading(input.workspaceId) {
        val status = when (input.status) {
            RowFilter.ALL -> null
            RowFilter.VALID -> RowStatus.VALID
            RowFilter.ERROR -> RowStatus.ERROR
            RowFilter.DUPLICATE -> RowStatus.DUPLICATE
        }
        import.rows(input.workspaceId, input.token, status, input.offset, input.limit)
    }

    override suspend fun commit(input: ImportCommitInput) = stores.writing(input.workspaceId) { store ->
        when (val prepared = import.prepare(store, input.workspaceId, input.token, input.includeDuplicates)) {
            is Result.Fail -> prepared
            is Result.Ok -> import.commit(store, input.workspaceId, input.token, input.includeDuplicates)
        }
    }

    override suspend fun discard(input: ImportDiscardInput) = stores.reading(input.workspaceId) {
        import.discard(input.workspaceId, input.token)
        Result.Ok(EmptyOutput())
    }
}
