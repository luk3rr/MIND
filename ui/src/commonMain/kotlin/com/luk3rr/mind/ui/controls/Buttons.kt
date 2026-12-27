/*
 * Filename: Buttons.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.TextButton as MaterialTextButton

internal val CONTROL_SHAPE = RoundedCornerShape(Corners.control)
private val PADDING = PaddingValues(horizontal = Space.m, vertical = Space.xs)
private val LINK_PADDING = PaddingValues(horizontal = Space.s, vertical = Space.xs)
private const val DISABLED_FILL = 0.5f
private const val DISABLED_TEXT = 0.45f

/** Past this, what has no space in it is not a word but something like an address, which may break. */
private val LONGEST_WORD = 200.dp

/** A word of a label is never broken: the button is as wide as its longest one, even if its place is narrower. */
private fun Modifier.wholeWords() = layout { measurable, constraints ->
    val word = minOf(measurable.minIntrinsicWidth(constraints.maxHeight), LONGEST_WORD.roundToPx())
    val placeable = measurable.measure(constraints.copy(maxWidth = maxOf(constraints.maxWidth, word)))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

private fun Modifier.control() = wholeWords().defaultMinSize(minWidth = TOUCH_TARGET, minHeight = TOUCH_TARGET)

/** The accent, faded while the action cannot be taken, but still seen to be the main one. */
@Composable
private fun mainColors(): ButtonColors {
    val palette = LocalPalette.current
    return ButtonDefaults.buttonColors(
        disabledContainerColor = palette.accent.copy(alpha = DISABLED_TEXT),
        disabledContentColor = palette.onAccent,
    )
}

/** The main action of a place, filled with the accent. */
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = mainColors(),
    content: @Composable RowScope.() -> Unit,
) {
    MaterialButton(
        onClick,
        modifier.control(),
        enabled,
        shape = CONTROL_SHAPE,
        colors = colors,
        contentPadding = PADDING,
        content = content,
    )
}

/** Any other action: a raised grey button, which is still seen to be a button while it cannot be pressed. */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    border: BorderStroke? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val text = MaterialTheme.colorScheme.onSurface
    MaterialOutlinedButton(
        onClick,
        modifier.control(),
        enabled,
        shape = CONTROL_SHAPE,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = palette.raised,
            contentColor = text,
            disabledContainerColor = palette.raised.copy(alpha = DISABLED_FILL),
            disabledContentColor = text.copy(alpha = DISABLED_TEXT),
        ),
        border = border ?: BorderStroke(1.dp, palette.line),
        contentPadding = PADDING,
        content = content,
    )
}

/** A quiet action, written like a link. */
@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    MaterialTextButton(
        onClick,
        modifier.control(),
        enabled,
        shape = CONTROL_SHAPE,
        colors = ButtonDefaults.textButtonColors(
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_TEXT),
            contentColor = MaterialTheme.colorScheme.primary,
            containerColor = Color.Transparent,
        ),
        contentPadding = LINK_PADDING,
        content = content,
    )
}

/**
 * The one button of what destroys or gives up something. [confirm] is the button of a confirmation, filled with the
 * color of danger; otherwise it is the action in the screen, a grey button written in that color.
 */
@Composable
fun DangerButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    confirm: Boolean = false,
    /** `false` where the same button also confirms what destroys nothing; it is then an ordinary main button. */
    danger: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val color = MaterialTheme.colorScheme.error
    if (!danger) {
        Button(onClick, modifier, enabled, content = content)
    } else if (confirm) {
        val colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = MaterialTheme.colorScheme.onError,
            disabledContainerColor = color.copy(alpha = DISABLED_TEXT),
            disabledContentColor = MaterialTheme.colorScheme.onError,
        )
        Button(onClick, modifier, enabled, colors, content)
    } else {
        MaterialOutlinedButton(
            onClick,
            modifier.control(),
            enabled,
            shape = CONTROL_SHAPE,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = palette.raised,
                contentColor = color,
                disabledContainerColor = palette.raised.copy(alpha = DISABLED_FILL),
                disabledContentColor = color.copy(alpha = DISABLED_TEXT),
            ),
            border = BorderStroke(1.dp, palette.line),
            contentPadding = PADDING,
            content = content,
        )
    }
}
