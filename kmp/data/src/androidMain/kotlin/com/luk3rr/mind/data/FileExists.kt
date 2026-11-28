/*
 * Filename: FileExists.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File

internal actual fun fileExists(path: String): Boolean = File(path).isFile
