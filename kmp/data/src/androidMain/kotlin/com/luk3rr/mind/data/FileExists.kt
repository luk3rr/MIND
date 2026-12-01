/*
 * Filename: FileExists.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal actual fun fileExists(path: String): Boolean = File(path).isFile

internal actual fun readTextOrNull(path: String): String? = File(path).takeIf { it.isFile }?.readText()

internal actual fun readBytesOrNull(path: String): ByteArray? = File(path).takeIf { it.isFile }?.readBytes()

/** Android cannot see the processes of other apps, so a lock is never taken as active there. */
internal actual fun isProcessAlive(pid: Int): Boolean = false

internal actual fun writeTextAtomically(path: String, text: String) {
    val target = File(path)
    target.absoluteFile.parentFile?.mkdirs()
    val temporary = File(target.absolutePath + ".tmp")
    temporary.writeText(text)
    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}

internal actual fun createDirectories(path: String) {
    File(path).mkdirs()
}

internal actual fun deleteRecursively(path: String): Boolean = File(path).deleteRecursively()

internal actual fun nfkc(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)

internal actual fun systemTzOffset(epochMs: Long): Int = -(
    java.util.TimeZone.getDefault().getOffset(epochMs) /
        MS_PER_MINUTE
    )

private const val MS_PER_MINUTE = 60_000
