/*
 * Filename: DesktopBookFiles.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.acervo.BookFiles
import com.luk3rr.mind.core.acervo.FoundFile
import com.luk3rr.mind.core.acervo.Listing
import com.luk3rr.mind.core.acervo.OTHER_BOOK_FORMATS_NAMES
import com.luk3rr.mind.core.acervo.extensionOf
import com.luk3rr.mind.core.acervo.isHiddenName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

private const val HASH_BUFFER = 1 shl 20
private const val MAX_OPF_BYTES = 2L shl 20
private const val MAX_COVER_BYTES = 20L shl 20
private val OPF_TITLE =
    Regex("<dc:title[^>]*>(.*?)</dc:title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

private val OPF_CREATOR =
    Regex("<dc:creator[^>]*>(.*?)</dc:creator>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

private fun unescaped(text: String) = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
    .replace("&apos;", "'").replace("&amp;", "&")

/**
 * The book folder on a desktop: it lists the PDFs without opening them, follows no link to a folder and enters no
 * hidden one, and reads nothing else but the Calibre files beside a book. Covers are kept under `cache/acervo` of the
 * data folder; they are made again when missing.
 */
@Suppress("TooManyFunctions") // one function for each thing the port asks of the folder
internal class DesktopBookFiles(dataDir: String) : BookFiles {
    private val covers = File(dataDir, "cache/acervo")

    private fun file(root: String, relPath: String) = File(root, relPath)

    override suspend fun accessible(root: String) = withContext(Dispatchers.IO) {
        File(root).let { it.isDirectory && it.canRead() }
    }

    override suspend fun list(root: String): Listing? = withContext(Dispatchers.IO) {
        val top = File(root).toPath()
        if (!Files.isDirectory(top) || !Files.isReadable(top)) return@withContext null
        val pdfs = mutableListOf<FoundFile>()
        val others = sortedMapOf<String, Int>()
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
                    val extension = extensionOf(name)
                    val regular = attrs.isRegularFile || (attrs.isSymbolicLink && Files.isRegularFile(path))
                    if (!regular || isHiddenName(name)) return FileVisitResult.CONTINUE
                    if (extension == "pdf") {
                        val real = if (attrs.isSymbolicLink) {
                            Files.readAttributes(
                                path,
                                BasicFileAttributes::class.java,
                            )
                        } else {
                            attrs
                        }
                        pdfs += FoundFile(
                            top.relativize(path).joinToString("/") { it.toString() },
                            real.size(),
                            real.lastModifiedTime().toMillis(),
                        )
                    } else if (extension in OTHER_BOOK_FORMATS_NAMES) {
                        others.merge(extension, 1, Int::plus)
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(path: Path, error: IOException): FileVisitResult = FileVisitResult.CONTINUE
            },
        )
        Listing(pdfs, others)
    }

    override suspend fun stat(root: String, relPath: String): FoundFile? = withContext(Dispatchers.IO) {
        file(root, relPath).takeIf { it.isFile }?.let { FoundFile(relPath, it.length(), it.lastModified()) }
    }

    override suspend fun hash(root: String, relPath: String): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        file(root, relPath).inputStream().use { input ->
            val buffer = ByteArray(HASH_BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** The text of `metadata.opf` beside a book, when there is one of a sane size. */
    private fun opfText(root: String, relPath: String): String? {
        val opf = File(file(root, relPath).parentFile, "metadata.opf")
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

    override suspend fun saveCover(name: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        covers.mkdirs()
        val target = File(covers, name)
        val partial = File(covers, "$name.part")
        partial.writeBytes(bytes)
        Files.move(partial.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        Unit
    }

    override suspend fun readCover(name: String): ByteArray? = withContext(Dispatchers.IO) {
        File(covers, name).takeIf { it.isFile }?.readBytes()
    }

    override suspend fun hasCover(name: String) = withContext(Dispatchers.IO) { File(covers, name).isFile }

    override suspend fun deleteCover(name: String) = withContext(Dispatchers.IO) {
        File(covers, name).delete()
        Unit
    }
}
