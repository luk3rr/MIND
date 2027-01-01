/*
 * Filename: acervo/FakeBooks.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.Glyph
import com.luk3rr.mind.core.reader.PdfDocuments
import com.luk3rr.mind.core.reader.PixelArea
import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.Incoming
import kotlinx.coroutines.yield

internal const val ROOT = "/books"

/** A file of the fake folder: its size, date and content (the hash stands for what the file holds). */
internal data class Disk(val size: Long, val modifiedMs: Long, val content: String)

/** A folder of books in memory that counts what is read from it. */
internal class FakeBookFiles : BookFiles {
    val disk = linkedMapOf<String, Disk>()
    val bookFolders = mutableSetOf<String>()
    val titles = mutableMapOf<String, String>()
    val authors = mutableMapOf<String, String>()
    val covers = mutableMapOf<String, ByteArray>()
    val cache = mutableMapOf<String, ByteArray>()
    var reachable = true
    var hashes = 0
    var lists = 0

    fun put(rel: String, size: Long = 100, modifiedMs: Long = 1_000, content: String = rel) {
        disk[rel] = Disk(size, modifiedMs, content)
    }

    override suspend fun accessible(root: String) = reachable

    override suspend fun list(root: String): Listing? {
        lists += 1
        if (!reachable) return null
        return Listing(disk.map { (rel, file) -> FoundFile(rel, file.size, file.modifiedMs) }, bookFolders.toSet())
    }

    override suspend fun stat(root: String, relPath: String) =
        disk[relPath]?.let { FoundFile(relPath, it.size, it.modifiedMs) }

    override suspend fun hash(root: String, relPath: String): String {
        hashes += 1
        return "sha:" + checkNotNull(disk[relPath]).content
    }

    override suspend fun calibreTitle(root: String, relPath: String) = titles[relPath]

    override suspend fun calibreAuthor(root: String, relPath: String) = authors[relPath]

    override suspend fun calibreCover(root: String, relPath: String) = covers[relPath]

    override suspend fun saveCover(name: String, bytes: ByteArray) {
        cache[name] = bytes
    }

    override suspend fun readCover(name: String) = cache[name]

    override suspend fun hasCover(name: String) = name in cache

    override suspend fun deleteCover(name: String) {
        cache.remove(name)
    }

    var fixed: String? = null
    override val fixedRoot: String? get() = fixed
    override var receivedFolder: String = "MIND"
    val downloads = mutableMapOf<String, String>()
    var freeBytes = Long.MAX_VALUE

    override fun digest(bytes: ByteArray) = "digest:" + bytes.decodeToString()

    private fun pathFor(name: String): String {
        val stem = fileStem(name)
        val extension = extensionOf(name).ifEmpty { "pdf" }
        val folder = if (receivedFolder.isEmpty()) "" else "$receivedFolder/"
        return generateSequence(1) { it + 1 }
            .map { folder + if (it == 1) "$stem.$extension" else "$stem ($it).$extension" }
            .first { it !in disk }
    }

    private fun keep(name: String, content: String): FoundFile {
        val path = pathFor(name)
        put(path, content.length.toLong(), 2_000, content)
        return FoundFile(path, content.length.toLong(), 2_000)
    }

    override suspend fun partLength(root: String, hash: String) = downloads[hash]?.length?.toLong() ?: 0

    override suspend fun appendPart(root: String, hash: String) = object : Incoming {
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            downloads[hash] = downloads[hash].orEmpty() + bytes.decodeToString(offset, offset + length)
        }

        override fun close() = Unit
    }

    override suspend fun finishPart(root: String, hash: String, size: Long, name: String): FoundFile? {
        val content = downloads.remove(hash) ?: return null
        return if (content.length.toLong() == size && "sha:$content" == hash) keep(name, content) else null
    }

    override suspend fun discardPart(root: String, hash: String) {
        downloads.remove(hash)
    }

    override suspend fun parts(root: String) = downloads.keys.toList()

    override suspend fun import(root: String, name: String, write: suspend (ByteSink) -> Unit): FoundFile {
        var content = ""
        write(
            object : ByteSink {
                override fun write(bytes: ByteArray, offset: Int, length: Int) {
                    content += bytes.decodeToString(offset, offset + length)
                }
            },
        )
        return keep(name, content)
    }

    override suspend fun free(root: String) = freeBytes

    override suspend fun read(root: String, relPath: String, from: Long, sink: ByteSink) {
        val bytes = checkNotNull(disk[relPath]).content.encodeToByteArray()
        sink.write(bytes, from.toInt(), bytes.size - from.toInt())
    }

    override suspend fun delete(root: String, relPath: String) {
        disk.remove(relPath)
    }
}

/** PDF files in memory, by path, that count how many times they are opened. */
internal class FakePdfs : PdfDocuments {
    val pages = mutableMapOf<String, Int>()
    val titles = mutableMapOf<String, String>()
    val authors = mutableMapOf<String, String>()
    val locked = mutableSetOf<String>()
    val broken = mutableSetOf<String>()
    var opened = 0
    var released = 0

    fun add(rel: String, pageCount: Int = 10, title: String? = null) {
        pages["$ROOT/$rel"] = pageCount
        title?.let { titles["$ROOT/$rel"] = it }
    }

    override suspend fun pageSizes(path: String): List<PageSize> {
        yield()
        opened += 1
        if (path in locked) throw ExtractionException(ErrorCode.PDF_PROTECTED, "senha")
        if (path in broken || path !in pages) throw ExtractionException(ErrorCode.EXTRACTION_FAILED, "corrompido")
        return List(checkNotNull(pages[path])) { PageSize(600.0, 800.0) }
    }

    override suspend fun outline(path: String): List<OutlineEntry> = emptyList()

    override suspend fun glyphs(path: String, page: Int): List<Glyph> = emptyList()

    override suspend fun draw(path: String, page: Int, scale: Double, area: PixelArea?) =
        PageImage(path.toByteArray(), 1, 1)

    override suspend fun title(path: String) = titles[path]

    override suspend fun author(path: String) = authors[path]

    override suspend fun release(path: String) {
        released += 1
    }
}
