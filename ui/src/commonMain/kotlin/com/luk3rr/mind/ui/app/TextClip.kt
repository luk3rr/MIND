/*
 * Filename: TextClip.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.ui.platform.ClipEntry

/** A clipboard entry holding plain text; each platform builds it its own way. */
internal expect fun textClip(text: String): ClipEntry
