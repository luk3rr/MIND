/*
 * Filename: BarPanel.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val PANEL_WIDTH = 330.dp

/** Wider than the bar is tall, so that a finger finds it. */
private val BUTTON_WIDTH = 48.dp

/**
 * A button of a bar of height [height] that shows only [icon], in the middle of a wide target. [description] is the
 * tip of the pointer and what a screen reader says; [selected] raises it while what it opened is on the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarIconButton(
    description: String,
    tag: String,
    height: Dp,
    onClick: () -> Unit,
    selected: Boolean = false,
    icon: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    val tip = rememberTooltipState()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip(containerColor = palette.frame, contentColor = palette.text, shadowElevation = 4.dp) {
                Text(description)
            }
        },
        state = tip,
    ) {
        Box(
            Modifier.width(BUTTON_WIDTH).height(height).clip(RoundedCornerShape(Corners.control))
                .background(if (selected) palette.raised else palette.frame)
                .clickable(role = Role.Button) {
                    tip.dismiss()
                    onClick()
                }
                .semantics { contentDescription = description }
                .testTag(tag),
            contentAlignment = Alignment.Center,
        ) { icon() }
    }
}

/**
 * A [BarIconButton] that opens a small panel anchored to it, like the list of a "Mais" menu: a click outside, Esc or
 * back closes only the panel. [panel] gets what closes it.
 */
@Composable
fun BarPanelButton(
    description: String,
    tag: String,
    height: Dp,
    icon: @Composable () -> Unit,
    panel: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        BarIconButton(description, tag, height, { open = true }, open, icon)
        DropdownMenu(open, { open = false }) {
            Column(
                Modifier.width(PANEL_WIDTH).padding(horizontal = Space.m, vertical = Space.xs).testTag("$tag-panel"),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) { panel { open = false } }
        }
    }
}
