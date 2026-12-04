/*
 * Filename: TextClip.android.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

internal actual fun textClip(text: String): ClipEntry = ClipEntry(ClipData.newPlainText("MIND", text))
