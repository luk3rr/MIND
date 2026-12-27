/*
 * Filename: FoldButton.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.luk3rr.mind.ui.theme.LocalPalette

/** The arrow at the head of something that can be folded down to that head; [name] is what it folds. */
@Composable
fun FoldButton(
    open: Boolean,
    name: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalPalette.current
    Box(
        modifier.size(TOUCH_TARGET).clip(CONTROL_SHAPE)
            .clickable(enabled = enabled, role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = "${if (open) "Recolher" else "Expandir"} $name" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (open) "▾" else "▸",
            color = if (enabled) palette.accent else palette.muted,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
