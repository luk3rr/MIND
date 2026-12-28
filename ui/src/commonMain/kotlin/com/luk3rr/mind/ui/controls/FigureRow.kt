/*
 * Filename: FigureRow.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.Space

private val TWO_BY_TWO_BELOW = 600.dp

/**
 * Cards with one figure each, side by side and equally wide; in a narrow window they go two in each line, so their
 * labels do not break in the middle of a word. Each figure fills the modifier it is given.
 */
@Composable
fun FigureRow(vararg figures: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perLine = if (maxWidth < TWO_BY_TWO_BELOW) 2 else figures.size
        Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
            figures.toList().chunked(perLine).forEach { line ->
                // As tall as the tallest, where a label takes two lines.
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    line.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}
