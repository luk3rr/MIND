/*
 * Filename: ImportFakes.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.ImportApi
import com.luk3rr.mind.core.ImportFile
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImportCommitInput
import com.luk3rr.mind.core.contract.ImportDiscardInput
import com.luk3rr.mind.core.contract.ImportOutcome
import com.luk3rr.mind.core.contract.ImportPreview
import com.luk3rr.mind.core.contract.ImportRowsInput
import com.luk3rr.mind.core.contract.PreviewRow
import com.luk3rr.mind.core.contract.PreviewTotals
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RowFilter
import com.luk3rr.mind.core.contract.RowPage
import com.luk3rr.mind.core.contract.RowStatus
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.importing.ImportKind
import com.luk3rr.mind.core.importing.TemplateFormat

internal val IMPORT_ROWS = listOf(
    PreviewRow(2, RowStatus.VALID, "Qual é a capital da França?", "Geografia", true, null),
    PreviewRow(3, RowStatus.VALID, "A capital da Itália é {{c1::Roma}}.", "Geografia", false, null),
    PreviewRow(4, RowStatus.ERROR, "Sem verso", null, false, "O verso do card não pode ficar vazio."),
    PreviewRow(5, RowStatus.DUPLICATE, "O que é uma célula?", null, false, "Já existe um item igual neste workspace."),
    PreviewRow(
        6,
        RowStatus.VALID,
        "Com figura",
        "Figuras",
        true,
        null,
        "A imagem “x.png” não está no .zip. A linha entra sem elas.",
    ),
)

/** An import that reads whatever file it is given as the rows above, and remembers what it was asked. */
class ScriptedImport(private val reject: String? = null, private val rows: List<PreviewRow> = IMPORT_ROWS) : ImportApi {
    val calls = mutableListOf<String>()

    override fun template(kind: ImportKind, format: TemplateFormat) =
        "modelo ${kind.wire} ${format.wire}".encodeToByteArray()

    override suspend fun preview(file: ImportFile): Result<ImportPreview> {
        calls += "preview:${file.kind.wire}:${file.fileName}"
        if (reject != null) return fail(ErrorCode.IMPORT_FILE_INVALID, reject)
        val valid = rows.count { it.status == RowStatus.VALID }
        val totals =
            PreviewTotals(
                rows.size,
                valid,
                rows.count { it.status == RowStatus.ERROR },
                rows.count {
                    it.status ==
                        RowStatus.DUPLICATE
                },
            )
        return Result.Ok(ImportPreview("token-1", file.fileName, totals, listOf("Geografia", "Figuras"), rows, false))
    }

    override suspend fun previewRows(input: ImportRowsInput): Result<RowPage> {
        calls += "rows:${input.status.name.lowercase()}:${input.offset}"
        val status = when (input.status) {
            RowFilter.ALL -> null
            RowFilter.VALID -> RowStatus.VALID
            RowFilter.ERROR -> RowStatus.ERROR
            RowFilter.DUPLICATE -> RowStatus.DUPLICATE
        }
        val matching = rows.filter { status == null || it.status == status }
        return Result.Ok(RowPage(matching.drop(input.offset).take(input.limit), matching.size))
    }

    override suspend fun commit(input: ImportCommitInput): Result<ImportOutcome> {
        calls += "commit:${input.includeDuplicates.joinToString(",")}"
        val valid = rows.count { it.status == RowStatus.VALID }
        val included = input.includeDuplicates.size
        return Result.Ok(ImportOutcome(valid + included, 1 - included, 1, 2))
    }

    override suspend fun discard(input: ImportDiscardInput): Result<EmptyOutput> {
        calls += "discard"
        return Result.Ok(EmptyOutput())
    }
}
