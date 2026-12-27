/*
 * Filename: Segmented.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

/** A [Segmented] over values rather than positions; nothing is filled when [selected] is none of them. */
@Composable
fun <T> SegmentedChoice(
    choices: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    tag: (T) -> String,
    modifier: Modifier = Modifier,
) {
    Segmented(
        choices.map(label),
        choices.indexOf(selected),
        { onSelect(choices[it]) },
        { tag(choices[it]) },
        modifier,
    )
}

/**
 * A choice among a few, all of them in sight in one sunken frame, the chosen one filled: it reads as an option and not
 * as a text or as a button that acts. The segments go to another line when they do not fit.
 */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    tag: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalPalette.current
    FlowRow(
        modifier.clip(CONTROL_SHAPE).background(palette.frame).border(1.dp, palette.line, CONTROL_SHAPE)
            .padding(Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        options.forEachIndexed { index, label ->
            val chosen = index == selected
            Box(
                Modifier.wholeWords().clip(CONTROL_SHAPE).background(if (chosen) colors.primary else Color.Transparent)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(index) }
                    .heightIn(min = TOUCH_TARGET).padding(horizontal = Space.m).testTag(tag(index)),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (chosen) colors.onPrimary else colors.onSurface)
            }
        }
    }
}
