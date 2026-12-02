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
    val file = File(root, relative)
    if (!file.isFile) return null
    // The real paths follow links on every system (the canonical ones do not on Windows), so a link that leads out of
    // the folder is refused.
    val real = file.toPath().toRealPath()
    return real.toString().takeIf { real.startsWith(File(root, "files").toPath().toRealPath()) }
}
