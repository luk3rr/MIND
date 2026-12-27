/*
 * Filename: Fit.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.luk3rr.mind.ui.theme.LocalTextScale

/** Past this, what has no space in it is not a word but something like an address, which may break. */
private val LONGEST_WORD = 200.sp

/**
 * For what is pressed and has a label: a word of it is never broken, so it is as wide as its longest one, even if its
 * place is narrower.
 */
internal fun Modifier.wholeWords() = layout { measurable, constraints ->
    val word = minOf(measurable.minIntrinsicWidth(constraints.maxHeight), LONGEST_WORD.roundToPx())
    val placeable = measurable.measure(constraints.copy(maxWidth = maxOf(constraints.maxWidth, word)))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** How many times their normal size the letters are: the choice made in the app and the one made in the system. */
@Composable
internal fun letterScale(): Float = LocalTextScale.current * LocalDensity.current.fontScale

/** A width that holds text: this one with normal letters, and wider as the letters grow. */
@Composable
internal fun Dp.withLetters(): Dp = this * letterScale().coerceAtLeast(1f)
