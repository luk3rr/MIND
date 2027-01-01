/*
 * Filename: FolderBookFiles.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.acervo.BookFiles
import com.luk3rr.mind.core.acervo.BookFormats
import com.luk3rr.mind.core.acervo.FoundFile
import com.luk3rr.mind.core.acervo.Listing
import com.luk3rr.mind.core.acervo.extensionOf
import com.luk3rr.mind.core.acervo.fileStem
import com.luk3rr.mind.core.acervo.isHiddenName
import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.Incoming
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

private const val METADATA = "metadata.opf"
private const val MAX_OPF_BYTES = 2L shl 20
private const val MAX_COVER_BYTES = 20L shl 20
private val OPF_TITLE =
    Regex("<dc:title[^>]*>(.*?)</dc:title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

private val OPF_CREATOR =
    Regex("<dc:creator[^>]*>(.*?)</dc:creator>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

private fun unescaped(text: String) = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
    .replace("&apos;", "'").replace("&amp;", "&")

private val HASH_NAME = Regex("^[0-9a-f]{64}$")
private const val PART = ".part"
private const val INCOMING = ".incoming"
private const val MAX_NAME = 120
private val UNSAFE_NAME = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

/** A name a file can have on every platform, taken from [name], without folders and without its extension. */
private fun safeStem(name: String): String {
    val stem = fileStem(name.trim().substringAfterLast('\\'))
    return stem.replace(UNSAFE_NAME, " ").trim().trimStart('.').take(MAX_NAME).trim().ifEmpty { "livro" }
}

/** A download or a new file that grows at its end; closing it keeps what arrived. */
private class Growing(private val file: File) : Incoming {
    private var output: FileOutputStream? = null

    private fun stream() = output ?: FileOutputStream(file, true).also { output = it }

    override fun write(bytes: ByteArray, offset: Int, length: Int) = stream().write(bytes, offset, length)

    override fun close() {
        output?.close()
        output = null
    }
}

/**
 * The folder of the books of a device: it lists the books without opening them, follows no link to a folder and enters
 * no hidden one, and reads nothing else but the Calibre files beside a book. What arrives from another device or is
 * added goes to [receivedFolder] under it, as a new file; nothing that was there is ever written over. Covers are
 * kept under `cache/acervo` of the data folder; they are made again when missing.
 */
@Suppress("TooManyFunctions") // one function for each thing the port asks of the folder
internal class FolderBookFiles(
    dataDir: String,
    /** The folder of a device that does not let the person choose one. */
    override val fixedRoot: String? = null,
    override val receivedFolder: String = "MIND",
) : BookFiles {
    private val covers = CoverFolder(File(dataDir, "cache/acervo"))

    private fun file(root: String, relPath: String) = File(root, relPath)

    override suspend fun accessible(root: String) = withContext(Dispatchers.IO) {
        if (root == fixedRoot) File(root).mkdirs()
        File(root).let { it.isDirectory && it.canRead() }
    }

    override suspend fun list(root: String): Listing? = withContext(Dispatchers.IO) {
        val top = File(root).toPath()
        if (!Files.isDirectory(top) || !Files.isReadable(top)) return@withContext null
        val books = mutableListOf<FoundFile>()
        val folders = mutableSetOf<String>()
        fun relative(path: Path) = top.relativize(path).joinToString("/") { it.toString() }
        Files.walkFileTree(
            top,
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult =
                    if (dir != top && isHiddenName(dir.fileName.toString())) {
                        FileVisitResult.SKIP_SUBTREE
                    } else {
                        FileVisitResult.CONTINUE
                    }

                override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                    val name = path.fileName.toString()
                    val regular = attrs.isRegularFile || (attrs.isSymbolicLink && Files.isRegularFile(path))
                    if (!regular || isHiddenName(name)) return FileVisitResult.CONTINUE
                    if (name == METADATA) folders += relative(path.parent)
                    if (extensionOf(name) in BookFormats.ALL) books += found(path, attrs)
                    return FileVisitResult.CONTINUE
                }

                private fun found(path: Path, attrs: BasicFileAttributes): FoundFile {
                    val real = if (attrs.isSymbolicLink) {
                        Files.readAttributes(path, BasicFileAttributes::class.java)
                    } else {
                        attrs
                    }
                    return FoundFile(relative(path), real.size(), real.lastModifiedTime().toMillis())
                }

                override fun visitFileFailed(path: Path, error: IOException): FileVisitResult = FileVisitResult.CONTINUE
            },
        )
        Listing(books, folders)
    }

    override suspend fun stat(root: String, relPath: String): FoundFile? = withContext(Dispatchers.IO) {
        file(root, relPath).takeIf { it.isFile }?.let { FoundFile(relPath, it.length(), it.lastModified()) }
    }

    override suspend fun hash(root: String, relPath: String): String =
        withContext(Dispatchers.IO) { sha256Hex(file(root, relPath)) }

    override fun digest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun arrivals(root: String) = File(File(root, receivedFolder), INCOMING)

    private fun partOf(root: String, hash: String): File {
        if (!HASH_NAME.matches(hash)) {
            throw SyncException(SyncErrorCode.HASH_MISMATCH, "Invalid file name in the exchange.")
        }
        return File(arrivals(root), hash + PART)
    }

    /** Moves [source] to a name of the folder of arrivals that no file has, made from [name]. */
    private fun keep(root: String, source: File, name: String): FoundFile {
        val folder = File(root, receivedFolder).apply { mkdirs() }
        val stem = safeStem(name)
        val extension = extensionOf(name.trim()).takeIf { it in BookFormats.ALL } ?: BookFormats.PDF
        val target = generateSequence(1) { it + 1 }
            .map { File(folder, if (it == 1) "$stem.$extension" else "$stem ($it).$extension") }
            .first { !it.exists() }
        // Without replacing: a file that appeared under the name meanwhile is the person's and stays.
        Files.move(source.toPath(), target.toPath())
        val relPath = listOf(receivedFolder, target.name).filter { it.isNotEmpty() }.joinToString("/")
        return FoundFile(relPath, target.length(), target.lastModified())
    }

    override suspend fun partLength(root: String, hash: String): Long =
        withContext(Dispatchers.IO) { partOf(root, hash).length() }

    override suspend fun appendPart(root: String, hash: String): Incoming = withContext(Dispatchers.IO) {
        partOf(root, hash).also { it.parentFile?.mkdirs() }.let(::Growing)
    }

    override suspend fun finishPart(root: String, hash: String, size: Long, name: String): FoundFile? =
        withContext(Dispatchers.IO) {
            val part = partOf(root, hash)
            if (part.length() == size && sha256Hex(part) == hash) {
                keep(root, part, name)
            } else {
                part.delete()
                null
            }
        }

    override suspend fun discardPart(root: String, hash: String) {
        withContext(Dispatchers.IO) { partOf(root, hash).delete() }
    }

    override suspend fun parts(root: String): List<String> = withContext(Dispatchers.IO) {
        arrivals(root).listFiles().orEmpty().map { it.name }.filter { it.endsWith(PART) }
            .map { it.removeSuffix(PART) }.filter { HASH_NAME.matches(it) }
    }

    override suspend fun import(root: String, name: String, write: suspend (ByteSink) -> Unit): FoundFile =
        withContext(Dispatchers.IO) {
            val draft = File.createTempFile("import-", PART, arrivals(root).apply { mkdirs() })
            try {
                Growing(draft).use { write(it) }
                keep(root, draft, name)
            } finally {
                draft.delete()
            }
        }

    override suspend fun free(root: String): Long = withContext(Dispatchers.IO) {
        generateSequence(File(root)) { it.parentFile }.firstOrNull { it.exists() }?.usableSpace ?: 0
    }

    override suspend fun read(root: String, relPath: String, from: Long, sink: ByteSink) = withContext(Dispatchers.IO) {
        val file = file(root, relPath)
        if (!file.isFile) throw SyncException(SyncErrorCode.FILE_MISSING, "The file is not here.")
        file.copyTo(sink, from)
    }

    override suspend fun delete(root: String, relPath: String) {
        withContext(Dispatchers.IO) { file(root, relPath).delete() }
    }

    /** The text of `metadata.opf` beside a book, when there is one of a sane size. */
    private fun opfText(root: String, relPath: String): String? {
        val opf = File(file(root, relPath).parentFile, METADATA)
        if (!opf.isFile || opf.length() > MAX_OPF_BYTES) return null
        return try {
            opf.readText()
        } catch (@Suppress("SwallowedException") unreadable: IOException) {
            null
        }
    }

    override suspend fun calibreTitle(root: String, relPath: String): String? = withContext(Dispatchers.IO) {
        opfText(root, relPath)?.let { text ->
            OPF_TITLE.find(text)?.groupValues?.get(1)?.let(::unescaped)?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    override suspend fun calibreAuthor(root: String, relPath: String): String? = withContext(Dispatchers.IO) {
        opfText(root, relPath)?.let { text ->
            OPF_CREATOR.findAll(text).map { unescaped(it.groupValues[1]).trim() }.filter { it.isNotEmpty() }
                .distinct().joinToString(", ").takeIf { it.isNotEmpty() }
        }
    }

    override suspend fun calibreCover(root: String, relPath: String): ByteArray? = withContext(Dispatchers.IO) {
        val cover = File(file(root, relPath).parentFile, "cover.jpg")
        if (!cover.isFile || cover.length() > MAX_COVER_BYTES) return@withContext null
        try {
            cover.readBytes()
        } catch (@Suppress("SwallowedException") unreadable: IOException) {
            null
        }
    }

    override suspend fun saveCover(name: String, bytes: ByteArray) = covers.save(name, bytes)

    override suspend fun readCover(name: String) = covers.read(name)

    override suspend fun hasCover(name: String) = covers.has(name)

    override suspend fun deleteCover(name: String) = covers.delete(name)
}
