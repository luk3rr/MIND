/*
 * Filename: HelpHint.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val ICON_SIZE = 18.dp
private val KEY_WIDTH = 150.dp
private val TOOLTIP_WIDTH = 380.dp

/**
 * A discreet "?" that lists [groups] with a click or a touch, and also while the pointer is over it. It reads
 * [description] for screen readers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpHint(description: String, groups: List<HelpGroup>, modifier: Modifier = Modifier) {
    val state = rememberTooltipState(isPersistent = true)
    HelpTooltip(state, modifier, { groups.forEach { group -> HelpGroupView(group) } }) {
        QuestionTarget(description, state)
    }
}

/**
 * A "?" that explains what is beside it: [text] opens with a click or a touch, and also while the pointer is over it.
 * What can be touched is larger than what is drawn.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpButton(description: String, text: String, modifier: Modifier = Modifier) {
    val state = rememberTooltipState(isPersistent = true)
    HelpTooltip(state, modifier, { Text(text, style = MaterialTheme.typography.bodySmall) }) {
        QuestionTarget(description, state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionTarget(description: String, state: TooltipState) {
    val scope = rememberCoroutineScope()
    Box(
        Modifier.size(TOUCH_TARGET).clip(CircleShape)
            .clickable(role = Role.Button) { scope.launch { state.show() } }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { QuestionMark() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HelpTooltip(
    state: TooltipState,
    modifier: Modifier,
    content: @Composable () -> Unit,
    anchor: @Composable () -> Unit,
) {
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
                ) { content() }
            }
        },
        state = state,
        modifier = modifier,
        content = anchor,
    )
}

@Composable
private fun QuestionMark() {
    val palette = LocalPalette.current
    Box(
        Modifier.size(ICON_SIZE)
            .border(1.dp, palette.line, CircleShape)
            .background(palette.raised, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("?", style = MaterialTheme.typography.labelSmall, color = palette.muted)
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
