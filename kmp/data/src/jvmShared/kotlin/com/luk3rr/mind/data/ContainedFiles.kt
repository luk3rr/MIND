/*
 * Filename: ContainedFiles.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File

internal actual fun containedFile(root: String, storedPath: String): String? {
    val relative = storedPath.takeIf { it.isNotEmpty() && !File(it).isAbsolute && ".." !in it.split('/', '\\') }
        ?: return null
    // The canonical paths follow links, so a link that leads out of the folder is refused.
    val file = File(root, relative).canonicalFile
    val folder = File(root, "files").canonicalPath + File.separator
    return file.path.takeIf { file.isFile && it.startsWith(folder) }
}
