/*
 * Filename: importing/Bundle.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("ThrowsCount", "TooGenericExceptionCaught") // see the notes of each function

package com.luk3rr.mind.core.importing

import com.luk3rr.mind.core.images.MAX_IMAGE_BYTES

/** What a `.zip` with a spreadsheet and its pictures may hold. */
private const val MAX_BUNDLE_ENTRIES = 5000
private const val MAX_BUNDLE_UNPACKED_BYTES = 1024L * 1024 * 1024

private object BundleMessages {
    const val NOT_ZIP = "O arquivo não é um .zip válido."
    const val NO_SHEET = "O .zip não tem uma planilha (.csv ou .xlsx)."
    const val MANY_SHEETS = "O .zip tem mais de uma planilha. Deixe só uma."
    const val TOO_MANY = "O .zip tem arquivos demais."
    const val UNPACKED = "O .zip, depois de aberto, ficaria grande demais. Ele não foi lido."
    const val SHEET_BIG = "A planilha do .zip tem mais de 10 MB."
    const val IMAGE_BIG = "Uma imagem do .zip é grande demais."
}

private fun isSheet(name: String) = name.lowercase().let { it.endsWith(".csv") || it.endsWith(".xlsx") }

private fun baseName(path: String) = path.substringAfterLast('/')

/** Files that a file manager adds to a zip and that are not content. */
private fun isNoise(name: String) = name.startsWith("__MACOSX/") || baseName(name).startsWith(".")

/** A path that climbs out of the archive, is absolute or names a drive: the zip reader of the app refuses them all. */
private fun isUnsafe(name: String) = name.startsWith("/") || name.contains('\\') || name.split('/').contains("..") ||
    Regex("^[A-Za-z]:").containsMatchIn(name)

/** The spreadsheet of a zip and the pictures it names; nothing is written to disk. */
internal class Bundle(
    val table: Table,
    val format: String,
    private val archive: ZipArchive,
    private val pictures: Map<String, Long>,
) : AutoCloseable {
    /** The paths whose file name (without folders) is [name], ignoring case; an exact path wins. */
    fun find(name: String): List<String> {
        val exact = pictures.keys.filter { it == name }
        if (exact.isNotEmpty()) return exact
        val wanted = baseName(name).lowercase()
        return pictures.keys.filter { baseName(it).lowercase() == wanted }
    }

    fun read(path: String): ByteArray = if (path !in pictures) {
        throw invalidFile(BundleMessages.NOT_ZIP)
    } else {
        archive.read(path, MAX_IMAGE_BYTES.toLong()) ?: throw tooBigFile(BundleMessages.IMAGE_BIG)
    }

    override fun close() = archive.close()
}

/**
 * Opens a `.zip` that holds one spreadsheet and the pictures it names. Unsafe paths and a total that would unpack to
 * too much are refused before anything is read.
 */
internal fun openBundle(bytes: ByteArray, formats: ImportFormats): Bundle {
    val archive = formats.openZip(bytes) ?: throw invalidFile(BundleMessages.NOT_ZIP)
    try {
        if (archive.files.size > MAX_BUNDLE_ENTRIES) throw tooBigFile(BundleMessages.TOO_MANY)
        if (archive.files.any { isUnsafe(it.name) }) throw invalidFile(BundleMessages.NOT_ZIP)
        if (archive.files.sumOf { it.size } > MAX_BUNDLE_UNPACKED_BYTES) throw tooBigFile(BundleMessages.UNPACKED)
        val content = archive.files.filter { !isNoise(it.name) }
        val sheets = content.filter { isSheet(it.name) }
        if (sheets.isEmpty()) throw invalidFile(BundleMessages.NO_SHEET)
        if (sheets.size > 1) throw invalidFile(BundleMessages.MANY_SHEETS)
        val sheet = sheets.single()
        if (sheet.size > MAX_IMPORT_BYTES) throw tooBigFile(BundleMessages.SHEET_BIG)
        val data = archive.read(sheet.name, MAX_IMPORT_BYTES) ?: throw tooBigFile(BundleMessages.SHEET_BIG)
        val extension = "." + sheet.name.substringAfterLast('.').lowercase()
        val (table, format) = tableFromBytes(data, extension, formats)
        val pictures = content.filter { !isSheet(it.name) }.associate { it.name to it.size }
        return Bundle(table, format, archive, pictures)
    } catch (failure: Throwable) {
        archive.close()
        throw failure
    }
}
