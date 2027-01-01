/*
 * Filename: acervo/BookFiles.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.Incoming

/**
 * The files of the catalog on a platform. In the folder of the books it only makes new files, for what arrives from
 * another device or is added, and removes those; the files that were there are only read. The cache of covers can be
 * deleted at any time.
 */
@Suppress("TooManyFunctions") // one function for each thing asked of the folder
interface BookFiles {
    /** The folder of a device that does not let the person choose one; `null` where the person chooses. */
    val fixedRoot: String? get() = null

    /** Where new files go, under the folder; empty for the folder itself. */
    val receivedFolder: String get() = ""

    /** Whether the folder can be read. */
    suspend fun accessible(root: String): Boolean

    /**
     * The book files of every format under [root], in all of its subfolders but the hidden ones, and the folders with
     * a `metadata.opf`; `null` when the folder cannot be read. Nothing but names, sizes and dates is read.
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

    /** The SHA-256 of [bytes], in lowercase hexadecimal. */
    fun digest(bytes: ByteArray): String

    /** How many bytes of the download of the file [hash] are already here. */
    suspend fun partLength(root: String, hash: String): Long

    /** Opens the download of the file [hash] to add bytes at its end. */
    suspend fun appendPart(root: String, hash: String): Incoming

    /**
     * Checks the download of [hash] (its size must be [size] and its SHA-256 [hash]) and gives it a name made from
     * [name] that no file has; `null`, and the download is gone, when it does not match.
     */
    suspend fun finishPart(root: String, hash: String, size: Long, name: String): FoundFile?

    suspend fun discardPart(root: String, hash: String)

    /** The hashes of the downloads that are not finished. */
    suspend fun parts(root: String): List<String>

    /** Makes a new file from what [write] gives, under a name made from [name] that no file has. */
    suspend fun import(root: String, name: String, write: suspend (ByteSink) -> Unit): FoundFile

    /** The bytes free on the disk of the folder. */
    suspend fun free(root: String): Long

    /** Streams a file from its byte [from] on; `FILE_MISSING` when it is not there. */
    suspend fun read(root: String, relPath: String, from: Long, sink: ByteSink)

    suspend fun delete(root: String, relPath: String)
}

/** Whether a folder or file is hidden: its name starts with a dot. */
fun isHiddenName(name: String): Boolean = name.startsWith(".")

/** The extension of a file name in lowercase, without the dot; empty when there is none. */
fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

/** The name of a file without the extension of its book format (and without its folders). */
fun fileStem(relPath: String): String {
    val name = relPath.substringAfterLast('/')
    val extension = extensionOf(name)
    return if (extension in BookFormats.ALL) name.dropLast(extension.length + 1) else name
}

/** The name a book has when nothing else says: [fileStem], trimmed. */
fun fileTitle(relPath: String): String = fileStem(relPath).trim()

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
