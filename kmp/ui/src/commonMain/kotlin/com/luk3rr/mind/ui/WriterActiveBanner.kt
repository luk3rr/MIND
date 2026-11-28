/*
 * Filename: WriterActiveBanner.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The text of the warning shown when another app may be writing the same data. */
const val WRITER_ACTIVE_MESSAGE: String =
    "O MIND (Electron) parece estar aberto sobre estes dados. Este app abre só para leitura."

/** Banner for the `WRITER_ACTIVE` warning of the core: the data is read-only and may be changing. */
@Composable
fun WriterActiveBanner(modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.errorContainer) {
        Text(
            WRITER_ACTIVE_MESSAGE,
            modifier = Modifier.padding(12.dp),
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}
