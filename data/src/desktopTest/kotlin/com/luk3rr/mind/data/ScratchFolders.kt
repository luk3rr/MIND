/*
 * Filename: ScratchFolders.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File
import java.nio.file.Files
import java.util.Collections

private val made: MutableList<File> = Collections.synchronizedList(mutableListOf())

/** Removes what the tests made when the test JVM ends, with its content (`deleteOnExit` leaves full folders). */
private val cleanup = Runtime.getRuntime().addShutdownHook(
    Thread {
        synchronized(made) { made.forEach { it.deleteRecursively() } }
    },
)

/** A temporary folder that is removed, with everything in it, when the tests end. */
fun scratchFolder(prefix: String): File {
    cleanup
    return Files.createTempDirectory(prefix).toFile().also { made += it }
}

/** A temporary file that is removed when the tests end. */
fun scratchFile(prefix: String, suffix: String): File {
    cleanup
    return Files.createTempFile(prefix, suffix).toFile().also { made += it }
}
