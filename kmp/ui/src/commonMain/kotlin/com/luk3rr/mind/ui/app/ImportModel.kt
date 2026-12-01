/*
 * Filename: ImportModel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.ImportFile
import com.luk3rr.mind.core.contract.ImportCommitInput
import com.luk3rr.mind.core.contract.ImportDiscardInput
import com.luk3rr.mind.core.contract.ImportOutcome
import com.luk3rr.mind.core.contract.ImportPreview
import com.luk3rr.mind.core.contract.ImportRowsInput
import com.luk3rr.mind.core.contract.PreviewRow
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RowFilter
import com.luk3rr.mind.core.importing.ImportKind
import com.luk3rr.mind.core.importing.TemplateFormat

private const val PAGE = 100

/** What the import of a spreadsheet says about itself, in sentences. */
internal fun totalsText(preview: ImportPreview): String {
    val t = preview.totals
    val images = if (t.images != null) " · ${t.images} imagens" else ""
    return "${t.rows} linhas: ${t.valid} válidas, ${t.errors} com erro, ${t.duplicates} repetidas$images"
}

/** The import of a spreadsheet of cards or questions: choose a file, look at what it says, confirm. */
@Suppress("TooManyFunctions") // one small function per step of the import
class ImportModel(private val core: CoreApi, private val workspaceId: Int) {
    var active by mutableStateOf(false)
        private set
    var kind by mutableStateOf(ImportKind.CARD)
    var preview: ImportPreview? by mutableStateOf(null)
        private set
    var filter by mutableStateOf(RowFilter.ALL)
        private set
    val rows = mutableStateListOf<PreviewRow>()
    var total by mutableStateOf(0)
        private set
    var included: Set<Int> by mutableStateOf(emptySet())
        private set
    var outcome: ImportOutcome? by mutableStateOf(null)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var notice: String? by mutableStateOf(null)
        private set

    fun open() {
        active = true
        reset()
    }

    private fun reset() {
        preview = null
        outcome = null
        error = null
        notice = null
        included = emptySet()
        rows.clear()
        filter = RowFilter.ALL
    }

    /** Leaves the screen at once (the menu was used); a preview that waits expires by itself. */
    fun abandon() {
        active = false
        reset()
    }

    /** Leaves the import, throwing away a preview that waits. */
    suspend fun close() {
        discard()
        active = false
        reset()
    }

    private suspend fun discard() {
        preview?.let { core.imports.discard(ImportDiscardInput(workspaceId, it.token)) }
        preview = null
    }

    /** Reads the file the person chose and shows what it says. */
    suspend fun choose(file: PickedFile) {
        discard()
        outcome = null
        notice = null
        when (val result = core.imports.preview(ImportFile(workspaceId, kind, file.name, file.bytes))) {
            is Result.Ok -> {
                preview = result.data
                error = null
                included = emptySet()
                filter = RowFilter.ALL
                rows.clear()
                rows += result.data.rows
                total = result.data.totals.rows
            }

            is Result.Fail -> error = result.error.message
        }
    }

    /** Saves the template of the chosen kind through [save]; the notice says where it went. */
    suspend fun saveTemplate(format: TemplateFormat, save: FileSaver) {
        val name = "modelo-${if (kind == ImportKind.CARD) "cartoes" else "questoes"}.${format.wire}"
        val saved = save(name, core.imports.template(kind, format))
        notice = if (saved) "Template salvo." else null
    }

    suspend fun filterBy(status: RowFilter) {
        filter = status
        loadPage(0)
    }

    private suspend fun loadPage(offset: Int) {
        val token = preview?.token ?: return
        when (val result = core.imports.previewRows(ImportRowsInput(workspaceId, token, filter, offset, PAGE))) {
            is Result.Ok -> {
                if (offset == 0) rows.clear()
                rows += result.data.rows
                total = result.data.total
            }

            is Result.Fail -> error = result.error.message
        }
    }

    suspend fun more() = loadPage(rows.size)

    fun toggle(line: Int) {
        included = if (line in included) included - line else included + line
    }

    /** How many items the confirmation would store: the valid rows and the repeated ones the person chose. */
    val willImport: Int get() = (preview?.totals?.valid ?: 0) + included.size

    suspend fun commit() {
        val shown = preview ?: return
        when (val result = core.imports.commit(ImportCommitInput(workspaceId, shown.token, included.sorted()))) {
            is Result.Ok -> {
                outcome = result.data
                preview = null
                rows.clear()
                error = null
            }

            is Result.Fail -> error = result.error.message
        }
    }
}
