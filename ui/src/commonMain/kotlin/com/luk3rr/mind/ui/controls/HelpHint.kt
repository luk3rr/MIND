/*
 * Filename: HelpHint.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val ICON_SIZE = 18.dp
private val KEY_WIDTH = 150.dp
private val TOOLTIP_WIDTH = 380.dp

/**
 * A discreet "?" that lists [groups] in a tooltip while the pointer is over it. It reads [description] for screen
 * readers, so the list is not only a hover.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpHint(description: String, groups: List<HelpGroup>, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip(
                maxWidth = TOOLTIP_WIDTH,
                containerColor = palette.frame,
                contentColor = palette.text,
                shadowElevation = 4.dp,
            ) {
                Column(
                    Modifier.width(TOOLTIP_WIDTH - Space.m - Space.m).padding(vertical = Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    groups.forEach { group -> HelpGroupView(group) }
                }
            }
        },
        state = rememberTooltipState(isPersistent = true),
        modifier = modifier,
    ) {
        Box(
            Modifier.size(ICON_SIZE)
                .border(1.dp, palette.line, CircleShape)
                .background(palette.raised, CircleShape)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text("?", style = MaterialTheme.typography.labelSmall, color = palette.muted)
        }
    }
}

@Composable
private fun HelpGroupView(group: HelpGroup) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth()) {
        Text(group.title, style = MaterialTheme.typography.labelMedium, color = palette.accent)
        group.lines.forEach { (keys, what) ->
            Row(Modifier.fillMaxWidth()) {
                Text(keys, Modifier.width(KEY_WIDTH), style = MaterialTheme.typography.bodySmall, color = palette.text)
                Text(what, style = MaterialTheme.typography.bodySmall, color = palette.muted)
            }
        }
    }
}
