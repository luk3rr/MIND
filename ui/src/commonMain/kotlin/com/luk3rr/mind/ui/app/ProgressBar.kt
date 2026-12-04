/*
 * Filename: ProgressBar.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** How much of something is done, over a quiet track, so that nothing done does not look like everything done. */
@Composable
internal fun ProgressBar(fraction: Float) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        Modifier.fillMaxWidth(),
        trackColor = MaterialTheme.colorScheme.outline,
        drawStopIndicator = {},
    )
}
