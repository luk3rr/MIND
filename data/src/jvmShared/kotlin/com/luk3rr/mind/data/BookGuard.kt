/*
 * Filename: BookGuard.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.ingestion.ExtractionException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.ZipFile

private const val MOST_ENTRIES = 20_000
private const val BIGGEST_TEXT = 32L shl 20
private const val BIGGEST_ENTRY = 256L shl 20
private const val BIGGEST_BOOK = 1L shl 30
private val TEXT_ENTRIES = listOf(".html", ".xhtml", ".htm", ".xml", ".opf", ".ncx", ".css", ".svg")

/** Ways of hiding only the fonts of a book, which is no protection of its text. */
private val FONT_OBFUSCATIONS =
    listOf("http://www.idpf.org/2008/embedding", "http://ns.adobe.com/pdf/enc#RC")
private val ENCRYPTION_METHOD = Regex("""EncryptionMethod[^>]*Algorithm\s*=\s*["']([^"']*)["']""")

private const val PALM_TYPE_AT = 60L
private const val PALM_FIRST_RECORD_AT = 78L
private const val MOBI_ENCRYPTION_AT = 12

internal fun bookRefused(cause: Throwable? = null) =
    ExtractionException(ErrorCode.EXTRACTION_FAILED, "Não foi possível abrir o livro.", cause)

private fun bookProtected() = ExtractionException(ErrorCode.PDF_PROTECTED, "Protegido (DRM).")

/**
 * What is checked before the engine sees a book: protection it cannot open, and a zip made to exhaust the memory of
 * the device. Throws an [ExtractionException].
 */
internal fun checkBook(file: File) {
    try {
        RandomAccessFile(file, "r").use { input ->
            when {
                input.startsWithZip() -> checkZip(file)
                input.isEncryptedMobi() -> throw bookProtected()
            }
        }
    } catch (failure: IOException) {
        throw bookRefused(failure)
    }
}

private fun RandomAccessFile.startsWithZip(): Boolean {
    seek(0)
    return length() > 2 && read() == 'P'.code && read() == 'K'.code
}

private fun RandomAccessFile.isEncryptedMobi(): Boolean {
    if (length() < PALM_FIRST_RECORD_AT + Int.SIZE_BYTES) return false
    seek(PALM_TYPE_AT)
    val type = ByteArray("BOOKMOBI".length).also { readFully(it) }
    if (String(type, Charsets.US_ASCII) != "BOOKMOBI") return false
    seek(PALM_FIRST_RECORD_AT)
    val first = readInt().toLong()
    if (first < 0 || first + MOBI_ENCRYPTION_AT + Short.SIZE_BYTES > length()) throw bookRefused()
    seek(first + MOBI_ENCRYPTION_AT)
    return readUnsignedShort() != 0
}

private fun refuseWhen(condition: Boolean) {
    if (condition) throw bookRefused()
}

private fun checkSizes(zip: ZipFile) {
    refuseWhen(zip.size() > MOST_ENTRIES)
    var total = 0L
    for (entry in zip.entries()) {
        val text = TEXT_ENTRIES.any { entry.name.endsWith(it, ignoreCase = true) }
        refuseWhen(entry.size > if (text) BIGGEST_TEXT else BIGGEST_ENTRY)
        total += entry.size.coerceAtLeast(0)
    }
    refuseWhen(total > BIGGEST_BOOK)
}

private fun checkZip(file: File) {
    ZipFile(file).use { zip ->
        checkSizes(zip)
        val encryption = zip.getEntry("META-INF/encryption.xml") ?: return
        val xml = zip.getInputStream(encryption).use { it.readBytes().decodeToString() }
        val methods = ENCRYPTION_METHOD.findAll(xml).map { it.groupValues[1] }.toList()
        if (methods.isEmpty() || methods.any { it !in FONT_OBFUSCATIONS }) throw bookProtected()
    }
}
