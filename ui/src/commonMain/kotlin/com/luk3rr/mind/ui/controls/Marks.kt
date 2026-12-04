/*
 * Filename: Marks.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val PILL_FILL = 0.16f
private val METER_WIDTH = 56.dp
private val METER_HEIGHT = 4.dp

/** A short word about the state of a thing, in the color of that state. It is read, never pressed. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.background(color.copy(alpha = PILL_FILL), CircleShape).padding(horizontal = Space.s, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall,
        color = color,
    )
}

/** A rate from 0 to 1 as a short bar, to compare rows at a glance; the number is written next to it. */
@Composable
fun Meter(rate: Double, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.width(METER_WIDTH).height(METER_HEIGHT).clip(CircleShape).background(LocalPalette.current.line)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(rate.toFloat().coerceIn(0f, 1f)).background(color))
    }
}
