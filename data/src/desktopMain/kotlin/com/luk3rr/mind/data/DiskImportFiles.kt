/*
 * Filename: DiskImportFiles.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.MaterialFileError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ingestion.DEFAULT_MAX_UPLOAD_MB
import com.luk3rr.mind.core.listing.sortedByName
import com.luk3rr.mind.core.mcp.ImportFiles
import com.luk3rr.mind.core.mcp.ImportListing
import com.luk3rr.mind.core.mcp.ImportSource
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

private const val BYTES_PER_MB = 1024L * 1024L
private const val MAX_FILES = 100
private const val BUFFER = 64 * 1024
private val TYPES = setOf("pdf", "docx", "md", "markdown", "txt")

private const val NOT_FOUND = "give the absolute path of something that exists."

/**
 * Reads the files of this computer to import. A path is resolved to its real one (links and `..` followed), so the
 * kind checked is that of what is really read.
 */
internal class DiskImportFiles(private val maxBytes: Long = DEFAULT_MAX_UPLOAD_MB * BYTES_PER_MB) : ImportFiles {
    override fun file(path: String): Result<ImportSource> {
        val real = realPath(path) ?: return refused("path", NOT_FOUND)
        val source = source(real)
        return source.second?.let { refused("path", it) } ?: Result.Ok(checkNotNull(source.first))
    }

    override fun folder(path: String, recursive: Boolean): Result<ImportListing> {
        val real = realPath(path) ?: return refused("dir", NOT_FOUND)
        if (!Files.isDirectory(real)) return refused("dir", "it is not a folder.")
        val files = mutableListOf<ImportSource>()
        val errors = mutableListOf<MaterialFileError>()
        walk(real, recursive).forEach { found ->
            val target = realPath(found.toString())
            val (source, problem) = if (target == null) null to NOT_FOUND else source(target)
            if (source != null) files += source else errors += MaterialFileError(found.toString(), problem.orEmpty())
        }
        if (files.size > MAX_FILES) {
            return refused("dir", "it has ${files.size} files; at most $MAX_FILES per call. Import its subfolders.")
        }
        return Result.Ok(ImportListing(files.sortedByName { it.path }.distinctBy { it.path }, errors))
    }

    override fun size(path: String): Long? = runCatching { Files.size(Path.of(path)) }.getOrNull()

    override fun sha256(path: String): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(Path.of(path)).use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun realPath(path: String): Path? = try {
        Path.of(path).takeIf { it.isAbsolute }?.toRealPath()
    } catch (_: IOException) {
        null
    } catch (_: InvalidPathException) {
        null
    }

    /** The source of a real path, or why it cannot be imported. */
    private fun source(real: Path): Pair<ImportSource?, String?> {
        val name = real.fileName?.toString().orEmpty()
        val problem = when {
            !Files.isRegularFile(real) -> "it is not a file."
            name.substringAfterLast('.', "").lowercase() !in TYPES -> "only PDF, Word (.docx), Markdown or text files."
            Files.size(real) > maxBytes -> "it is larger than ${maxBytes / BYTES_PER_MB} MB."
            else -> null
        }
        if (problem != null) return null to problem
        return ImportSource(real.toString(), name, Files.size(real)) { Files.readAllBytes(real) } to null
    }

    /** What is in a folder, hidden entries left out; links to folders are not followed. */
    private fun walk(root: Path, recursive: Boolean): List<Path> {
        val found = mutableListOf<Path>()
        Files.walkFileTree(
            root,
            emptySet(),
            if (recursive) Int.MAX_VALUE else 1,
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes) =
                    if (dir != root && hidden(dir)) FileVisitResult.SKIP_SUBTREE else FileVisitResult.CONTINUE

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    // At the last level a folder arrives here too: it is not a file to import.
                    if (!hidden(file) && !attrs.isDirectory) found.add(file)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException) = FileVisitResult.CONTINUE
            },
        )
        return found.sortedByName { it.toString() }
    }

    private fun hidden(path: Path) = path.fileName?.toString()?.startsWith(".") == true

    private fun refused(field: String, message: String) =
        fail(ErrorCode.VALIDATION_ERROR, "$field: $message", listOf(FieldError(field, message)))
}
