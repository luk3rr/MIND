/*
 * Filename: Marks.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val PILL_FILL = 0.16f
private val METER_WIDTH = 56.dp
private val METER_HEIGHT = 4.dp
private val VALUE_WIDTH = 36.dp

/** A short word about the state of a thing, in the color of that state. It is read, never pressed. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.background(color.copy(alpha = PILL_FILL), CircleShape).padding(horizontal = Space.s, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** What is done and what is under way of a whole, as one bar as wide as its place; the numbers are written by it. */
@Composable
fun SplitMeter(done: Double, doing: Double, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Row(modifier.fillMaxWidth().height(METER_HEIGHT).clip(CircleShape).background(palette.line)) {
        listOf(done to palette.success, doing to palette.info).forEach { (rate, color) ->
            if (rate > 0) Box(Modifier.fillMaxHeight().weight(rate.toFloat()).background(color))
        }
        val rest = (1 - done - doing).toFloat()
        if (rest > 0) Box(Modifier.weight(rest))
    }
}

/** A rate from 0 to 1 as a short bar, to compare rows at a glance; the number is written next to it. */
@Composable
fun Meter(rate: Double, color: Color, modifier: Modifier = Modifier.width(METER_WIDTH)) {
    Box(modifier.height(METER_HEIGHT).clip(CircleShape).background(LocalPalette.current.line)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(rate.toFloat().coerceIn(0f, 1f)).background(color))
    }
}

/**
 * A rate as a bar that takes the width there is, followed by its number in a place of its own, so that the bars and the
 * numbers of different rows line up. Without a [rate] only the number's place is written.
 */
@Composable
fun MeterValue(rate: Double?, value: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rate == null) Box(Modifier.weight(1f)) else Meter(rate, color, Modifier.weight(1f))
        Text(value, Modifier.widthIn(min = VALUE_WIDTH.withLetters()), textAlign = TextAlign.End)
    }
}
