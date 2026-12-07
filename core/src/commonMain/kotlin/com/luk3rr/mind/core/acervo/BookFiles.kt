/*
 * Filename: acervo/BookFiles.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

/**
 * The files of the catalog on a platform. It only reads the folder of the books and only writes the cache of covers,
 * which can be deleted at any time.
 */
interface BookFiles {
    /** Whether the folder can be read. */
    suspend fun accessible(root: String): Boolean

    /**
     * The PDFs under [root], in all of its subfolders but the hidden ones, and the files of other book formats by
     * extension; `null` when the folder cannot be read. Nothing but names, sizes and dates is read.
     */
    suspend fun list(root: String): Listing?

    /** The size and date of a file, or `null` when it is not there. */
    suspend fun stat(root: String, relPath: String): FoundFile?

    /** The SHA-256 of the file, read in pieces so a large file is never held in memory. */
    suspend fun hash(root: String, relPath: String): String

    /** The title the Calibre file beside a book gives it, if there is one. */
    suspend fun calibreTitle(root: String, relPath: String): String?

    /** Who wrote a book, as the Calibre file beside it says (several authors joined by commas), if there is one. */
    suspend fun calibreAuthor(root: String, relPath: String): String? = null

    /** The `cover.jpg` beside a book, if there is one. */
    suspend fun calibreCover(root: String, relPath: String): ByteArray?

    suspend fun saveCover(name: String, bytes: ByteArray)

    suspend fun readCover(name: String): ByteArray?

    suspend fun hasCover(name: String): Boolean

    suspend fun deleteCover(name: String)
}

/** The extensions of the book formats that are not read yet, so a scan can say they were seen. */
val OTHER_BOOK_FORMATS_NAMES = setOf("epub", "mobi", "azw", "azw3", "djvu", "fb2", "cbz", "cbr", "lit")

/** Whether a folder or file is hidden: its name starts with a dot. */
fun isHiddenName(name: String): Boolean = name.startsWith(".")

/** The extension of a file name in lowercase, without the dot; empty when there is none. */
fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

/** The name a book has when nothing else says: the file name without `.pdf` (and without its folders). */
fun fileTitle(relPath: String): String =
    relPath.substringAfterLast('/').removeSuffix(".pdf").removeSuffix(".PDF").trim()

/** What the name of a book is, and where it came from: Calibre, then the metadata of the PDF, then the file name. */
fun titleOf(calibre: String?, pdf: String?, relPath: String): Pair<String, String> {
    val fromCalibre = calibre?.trim().orEmpty()
    val fromPdf = pdf?.trim().orEmpty()
    return when {
        fromCalibre.isNotEmpty() -> fromCalibre to TitleSource.CALIBRE
        fromPdf.isNotEmpty() -> fromPdf to TitleSource.PDF
        else -> fileTitle(relPath).ifEmpty { relPath } to TitleSource.FILE
    }
}

/** Who wrote a book: Calibre, then the metadata of the PDF; empty when neither says. */
fun authorOf(calibre: String?, pdf: String?): String =
    calibre?.trim()?.takeIf { it.isNotEmpty() } ?: pdf?.trim().orEmpty()

/** The path of a book on disk. */
fun joinPath(root: String, relPath: String): String = root.trimEnd('/', '\\') + "/" + relPath

/** The name of the cached cover of a book as it is now on disk; a file that changed gets another name. */
fun coverName(uid: String, size: Long, modifiedMs: Long, extension: String) = "$uid-$size-$modifiedMs.$extension"
