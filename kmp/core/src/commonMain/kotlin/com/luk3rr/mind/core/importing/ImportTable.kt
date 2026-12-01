/*
 * Filename: importing/ImportTable.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("ThrowsCount") // a file is refused with a message per reason

package com.luk3rr.mind.core.importing

import com.luk3rr.mind.core.text.trimJs

/** What one import accepts: this many data rows, in a file of this many bytes. */
internal const val MAX_IMPORT_ROWS = 5000
internal const val MAX_IMPORT_BYTES = 10L * 1024 * 1024

/** A spreadsheet that unpacks to more than this is refused before it is read. */
private const val MAX_UNPACKED_BYTES = 100L * 1024 * 1024
private const val MAX_ZIP_ENTRIES = 2000

/** A row of the table with the line the person sees it on (the header is line 1). */
internal class TableRow(val line: Int, val cells: List<String>)

/** The rows of a file as text, the header first. */
internal class Table(val header: List<String>, val rows: List<TableRow>)

/** Why a file cannot be imported: the code of the contract and a message for the person. */
internal class ImportFailure(val code: com.luk3rr.mind.core.contract.ErrorCode, message: String) : Exception(message)

internal object ImportMessages {
    const val EXTENSION = "Use um arquivo .csv ou .xlsx."
    const val TOO_BIG = "O arquivo tem mais de 10 MB. Divida a planilha em partes menores."
    const val TOO_MANY = "A planilha tem mais de 5.000 linhas. Divida o arquivo em partes menores."
    const val UNPACKED = "O arquivo, depois de aberto, ficaria grande demais. Ele não foi lido."
    const val NOT_XLSX = "O arquivo não é uma planilha .xlsx válida."
    const val UNREADABLE = "Não foi possível ler o arquivo. Confira se ele não está corrompido."
    const val EMPTY = "O arquivo está vazio. Baixe o template, preencha e tente de novo."
}

internal fun invalidFile(message: String) =
    ImportFailure(com.luk3rr.mind.core.contract.ErrorCode.IMPORT_FILE_INVALID, message)

internal fun tooBigFile(message: String) =
    ImportFailure(com.luk3rr.mind.core.contract.ErrorCode.IMPORT_LIMIT_EXCEEDED, message)

private fun isEmptyRow(cells: List<String>) = cells.all { trimJs(it).isEmpty() }

/** The header is the first row with something in it; empty rows after it are skipped but still count as lines. */
private fun toTable(raw: List<List<String>>): Table {
    val first = raw.indexOfFirst { !isEmptyRow(it) }
    if (first < 0) throw invalidFile(ImportMessages.EMPTY)
    val rows = mutableListOf<TableRow>()
    for (index in first + 1 until raw.size) {
        val cells = raw[index]
        if (isEmptyRow(cells)) continue
        rows += TableRow(index + 1, cells)
        if (rows.size > MAX_IMPORT_ROWS) {
            throw ImportFailure(
                com.luk3rr.mind.core.contract.ErrorCode.IMPORT_LIMIT_EXCEEDED,
                ImportMessages.TOO_MANY,
            )
        }
    }
    return Table(raw[first].map { trimJs(it) }, rows)
}

private fun readXlsxTable(bytes: ByteArray, formats: ImportFormats): List<List<String>> {
    if (bytes.size < 2 || bytes[0] != 'P'.code.toByte() || bytes[1] != 'K'.code.toByte()) {
        throw invalidFile(ImportMessages.NOT_XLSX)
    }
    val zip = formats.openZip(bytes) ?: throw invalidFile(ImportMessages.NOT_XLSX)
    zip.use {
        val unpacked = it.files.sumOf { file -> file.size }
        val largest = it.files.maxOfOrNull { file -> file.size } ?: 0L
        if (it.files.size > MAX_ZIP_ENTRIES || unpacked > MAX_UNPACKED_BYTES || largest > MAX_UNPACKED_BYTES / 2) {
            throw tooBigFile(ImportMessages.UNPACKED)
        }
    }
    return try {
        formats.readXlsx(bytes)
    } catch (_: IllegalStateException) {
        throw invalidFile(ImportMessages.UNREADABLE)
    } catch (_: IllegalArgumentException) {
        throw invalidFile(ImportMessages.UNREADABLE)
    }
}

/** The table of a `.csv` or `.xlsx` in memory; [extension] is lower case with the dot. */
internal fun tableFromBytes(bytes: ByteArray, extension: String, formats: ImportFormats): Pair<Table, String> =
    if (extension == ".csv") {
        toTable(readCsv(bytes.decodeToString())) to "csv"
    } else {
        toTable(readXlsxTable(bytes, formats)) to "xlsx"
    }

/** Reads a `.csv` or `.xlsx` the person chose; the limits are checked before the content is trusted. */
internal fun readTable(fileName: String, bytes: ByteArray, formats: ImportFormats): Pair<Table, String> {
    val extension = "." + fileName.substringAfterLast('.', "").lowercase()
    if (extension != ".csv" && extension != ".xlsx") {
        throw ImportFailure(com.luk3rr.mind.core.contract.ErrorCode.UNSUPPORTED_FILE, ImportMessages.EXTENSION)
    }
    if (bytes.size > MAX_IMPORT_BYTES) throw tooBigFile(ImportMessages.TOO_BIG)
    return tableFromBytes(bytes, extension, formats)
}
