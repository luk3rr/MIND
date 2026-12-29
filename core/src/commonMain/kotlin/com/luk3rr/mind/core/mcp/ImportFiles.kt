/*
 * Filename: ImportFiles.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.MaterialFileError
import com.luk3rr.mind.core.contract.Result

/** A file of this computer that may be imported; its content is read only when asked for. */
class ImportSource(
    /** The real path of the file. */
    val path: String,
    val name: String,
    val size: Long,
    private val read: () -> ByteArray,
) {
    fun bytes(): ByteArray = read()
}

/** What a folder holds: the files that may be imported and the ones refused, with why. */
class ImportListing(val files: List<ImportSource>, val refused: List<MaterialFileError>)

/**
 * The files of this computer the MCP client may import: any one of a kind the app reads, at the path it gives.
 * Implemented by the desktop app; a refusal names the field and the reason.
 */
interface ImportFiles {
    fun file(path: String): Result<ImportSource>

    fun folder(path: String, recursive: Boolean): Result<ImportListing>

    /** The SHA-256 of any file of this computer, to tell whether a content is already a material. */
    fun sha256(path: String): String?

    /** The size of any file of this computer. */
    fun size(path: String): Long?
}
