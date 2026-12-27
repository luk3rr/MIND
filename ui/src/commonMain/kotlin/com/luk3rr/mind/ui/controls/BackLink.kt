/*
 * Filename: BackLink.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** The way back, at the top of a screen that was opened from another, named after the screen it leads to. */
@Composable
fun BackLink(destination: String, tag: String, modifier: Modifier = Modifier, onBack: () -> Unit) {
    TextButton(onBack, modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text("‹ $destination") }
}
