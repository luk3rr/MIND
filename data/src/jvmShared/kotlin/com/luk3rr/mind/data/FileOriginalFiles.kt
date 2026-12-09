/*
 * Filename: FileOriginalFiles.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.sync.FileStat
import com.luk3rr.mind.core.sync.OriginalFiles
import com.luk3rr.mind.core.sync.isOriginalPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The original files of the materials in the workspace folders of the data folder [dataDir]. */
internal class FileOriginalFiles(private val dataDir: String) : OriginalFiles {
    private fun workspaceDir(folder: String) = File(dataDir, "workspaces/$folder")

    /** The file at [storedPath], when the path is an original's and the file is inside the folder of the files. */
    private fun fileOf(folder: String, storedPath: String): File? {
        if (!isOriginalPath(storedPath)) return null
        return containedFile(workspaceDir(folder).path, storedPath)?.let(::File)
    }

    override suspend fun stat(folder: String, storedPath: String): FileStat? = withContext(Dispatchers.IO) {
        fileOf(folder, storedPath)?.let { FileStat(it.length(), it.lastModified()) }
    }

    override suspend fun hash(folder: String, storedPath: String): String = withContext(Dispatchers.IO) {
        sha256Hex(checkNotNull(fileOf(folder, storedPath)) { "the original is not there" })
    }
}
