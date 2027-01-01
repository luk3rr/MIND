/*
 * Filename: FictitiousMobi.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File
import java.nio.ByteBuffer

private const val PALM_HEADER = 78
private const val RECORD_ENTRY = 8
private const val TEXT_RECORD = 4096
private const val PALMDOC_HEADER = 16
private const val MOBI_HEADER = 232
private const val UTF8 = 65001
private const val AUTHOR = 100

@Suppress("MagicNumber") // the places of the fields are those of the format
private fun firstRecord(textLength: Int, textRecords: Int, encryption: Int): ByteArray {
    val name = BOOK_TITLE.encodeToByteArray()
    val author = BOOK_AUTHOR.encodeToByteArray()
    val exth = ByteBuffer.allocate(12 + 8 + author.size).apply {
        put("EXTH".encodeToByteArray())
        putInt(capacity())
        putInt(1)
        putInt(AUTHOR)
        putInt(8 + author.size)
        put(author)
    }.array()
    val nameAt = PALMDOC_HEADER + MOBI_HEADER + exth.size
    return ByteBuffer.allocate(nameAt + name.size + 2).apply {
        putShort(0, 1)
        putInt(4, textLength)
        putShort(8, textRecords.toShort())
        putShort(10, TEXT_RECORD.toShort())
        putShort(12, encryption.toShort())
        position(PALMDOC_HEADER)
        put("MOBI".encodeToByteArray())
        putInt(MOBI_HEADER)
        putInt(2)
        putInt(UTF8)
        putInt(84, nameAt)
        putInt(88, name.size)
        putInt(128, 0x40)
        position(PALMDOC_HEADER + MOBI_HEADER)
        put(exth)
        put(name)
    }.array()
}

/** A MOBI of made-up text, uncompressed and with no table of contents, as simple as the format allows. */
internal fun fictitiousMobi(file: File, chapters: Int = 3, paragraphs: Int = 40, encryption: Int = 0): File {
    val body = (1..chapters).joinToString("") { "<h1>Part $it</h1>" + chapterText(it, paragraphs) }
    val text = "<html><body>$body</body></html>".encodeToByteArray()
    val parts = text.indices.step(TEXT_RECORD).map { text.copyOfRange(it, minOf(it + TEXT_RECORD, text.size)) }
    val records = listOf(firstRecord(text.size, parts.size, encryption)) + parts
    val header = ByteBuffer.allocate(PALM_HEADER + records.size * RECORD_ENTRY + 2).apply {
        put("Fictitious".encodeToByteArray())
        position(60)
        put("BOOKMOBI".encodeToByteArray())
        position(76)
        putShort(records.size.toShort())
        var at = capacity()
        records.forEachIndexed { index, record ->
            putInt(at)
            putInt(index)
            at += record.size
        }
    }.array()
    file.outputStream().use { out ->
        out.write(header)
        records.forEach(out::write)
    }
    return file
}
