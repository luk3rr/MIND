/*
 * Filename: ScreenTitle.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.HelpButton
import com.luk3rr.mind.ui.theme.Space

/** The title of a screen, with the "?" that explains the screen when [help] is given. */
@Composable
internal fun ScreenTitle(title: String, help: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Text(title, Modifier.testTag(SCREEN_TITLE_TAG), style = MaterialTheme.typography.headlineMedium)
        HelpButton("Ajuda: $title", help, Modifier.testTag("screen-help"))
    }
}
