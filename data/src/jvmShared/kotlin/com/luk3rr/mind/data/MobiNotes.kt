/*
 * Filename: MobiNotes.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/** What a MOBI says of itself, which the engine does not read. */
internal data class MobiNotes(val title: String?, val author: String?)

private const val TYPE_AT = 60
private const val TYPE = "BOOKMOBI"
private const val RECORDS_AT = 78
private const val PALMDOC_HEADER = 16
private const val ENCODING_AT = 28
private const val FULL_NAME_AT = 84
private const val EXTH_FLAGS_AT = 128
private const val HAS_EXTH = 0x40
private const val UTF8 = 65001
private const val AUTHOR = 100
private const val UPDATED_TITLE = 503
private const val EXTH_HEADER = 12
private const val RECORD_HEADER = 8
private const val BIGGEST_HEADER = 1 shl 20

/** The first record of a MOBI, which holds its headers and names; `null` for a file that is not one. */
private fun headerOf(file: File): ByteBuffer? = file.inputStream().use { input ->
    val start = input.readNBytes(RECORDS_AT + RECORD_HEADER * 2)
    if (start.size < RECORDS_AT + RECORD_HEADER * 2) return null
    if (String(start, TYPE_AT, TYPE.length, Charsets.US_ASCII) != TYPE) return null
    val buffer = ByteBuffer.wrap(start)
    val from = buffer.getInt(RECORDS_AT)
    val size = buffer.getInt(RECORDS_AT + RECORD_HEADER) - from
    if (from < start.size || size !in PALMDOC_HEADER..BIGGEST_HEADER) return null
    input.skipNBytes((from - start.size).toLong())
    ByteBuffer.wrap(input.readNBytes(size))
}

private fun ByteBuffer.text(at: Int, length: Int): String? {
    if (at < 0 || length <= 0 || at > limit() - length) return null
    val charset = if (getInt(ENCODING_AT) == UTF8) Charsets.UTF_8 else charset("windows-1252")
    return String(array(), at, length, charset).trim().takeIf { it.isNotEmpty() }
}

/** The records of the extended header, which follows the MOBI one: kind to text, the first of each kind. */
private fun ByteBuffer.extended(): Map<Int, String> {
    if (getInt(EXTH_FLAGS_AT) and HAS_EXTH == 0) return emptyMap()
    var at = PALMDOC_HEADER + getInt(PALMDOC_HEADER + Int.SIZE_BYTES) + EXTH_HEADER
    val found = mutableMapOf<Int, String>()
    var left = getInt(at - Int.SIZE_BYTES)
    while (left-- > 0 && at in 0..limit() - RECORD_HEADER) {
        val size = getInt(at + Int.SIZE_BYTES)
        if (size < RECORD_HEADER) break
        text(at + RECORD_HEADER, size - RECORD_HEADER)?.let { found.putIfAbsent(getInt(at), it) }
        at += size
    }
    return found
}

/** The title and author kept in the headers of a MOBI; empty for a file that has none or cannot be read. */
internal fun mobiNotes(file: File): MobiNotes = try {
    val header = headerOf(file)
    if (header == null) {
        MobiNotes(null, null)
    } else {
        val records = header.extended()
        val named = header.text(header.getInt(FULL_NAME_AT), header.getInt(FULL_NAME_AT + Int.SIZE_BYTES))
        MobiNotes(records[UPDATED_TITLE] ?: named, records[AUTHOR])
    }
} catch (@Suppress("SwallowedException") failure: IOException) {
    MobiNotes(null, null)
} catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") cut: IndexOutOfBoundsException) {
    // A header shorter than it says.
    MobiNotes(null, null)
}
