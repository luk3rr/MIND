/*
 * Filename: FileExists.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File

internal actual fun fileExists(path: String): Boolean = File(path).isFile

internal actual fun readTextOrNull(path: String): String? = File(path).takeIf { it.isFile }?.readText()

internal actual fun isProcessAlive(pid: Int): Boolean = ProcessHandle.of(pid.toLong()).map { it.isAlive }.orElse(false)
