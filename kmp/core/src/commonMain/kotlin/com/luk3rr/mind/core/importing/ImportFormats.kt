/*
 * Filename: importing/ImportFormats.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.importing

/** A sheet to write: its name, its rows (the first one in bold) and the column widths. */
class SheetToWrite(val name: String, val rows: List<List<String>>, val widths: List<Int>)

/** One file of a zip archive: its path inside it and its size once unpacked. */
class ZipFileInfo(val name: String, val size: Long)

/** A zip archive opened from its bytes; reading never writes anything on disk. */
interface ZipArchive : AutoCloseable {
    /** The files (not the folders) in the order the archive lists them. */
    val files: List<ZipFileInfo>

    /** The bytes of a file, or `null` when it would unpack to more than [limit] bytes. */
    fun read(name: String, limit: Long): ByteArray?
}

/** The formats that need the platform: zip archives and `.xlsx` files. */
interface ImportFormats {
    /** The archive in [bytes], or `null` when they are not a valid zip. */
    fun openZip(bytes: ByteArray): ZipArchive?

    /** The cells of the first sheet of an `.xlsx` as text; throws when the file cannot be read. */
    fun readXlsx(bytes: ByteArray): List<List<String>>

    /** An `.xlsx` with these sheets. */
    fun writeXlsx(sheets: List<SheetToWrite>): ByteArray

    companion object {
        /** For stores and tests that read only CSV. */
        val None = object : ImportFormats {
            override fun openZip(bytes: ByteArray): ZipArchive? = null

            override fun readXlsx(bytes: ByteArray): List<List<String>> = error("xlsx is not supported here")

            override fun writeXlsx(sheets: List<SheetToWrite>): ByteArray = error("xlsx is not supported here")
        }
    }
}
