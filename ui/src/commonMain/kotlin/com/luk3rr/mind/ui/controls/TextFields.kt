/*
 * Filename: TextFields.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.theme.Space

private val DEFAULT_WIDTH = 280.dp

/** What goes around the text of a field besides its label. */
private class Around(
    val label: (@Composable () -> Unit)?,
    val placeholder: (@Composable () -> Unit)?,
    val suffix: (@Composable () -> Unit)?,
    val trailingIcon: (@Composable () -> Unit)?,
    val supportingText: (@Composable () -> Unit)?,
)

/**
 * A field where text is typed: its label above a compact box. The parameters are those of the field of Material, whose
 * place it takes.
 */
@Suppress("LongParameterList") // the parameters of the field of Material that the screens use
@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    minLines: Int = 1,
    /** The box takes all the height [modifier] gives the field, and the text starts at its top. */
    tall: Boolean = false,
    /**
     * What Enter does, in a field of one line that is all a form asks for; the keyboard of a touch screen shows "done".
     * Never given to text that goes to the model, where Enter breaks the line.
     */
    onConfirm: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val line = when {
        isError -> colors.error
        focused -> colors.primary
        else -> colors.outline
    }
    val around = Around(label, placeholder, suffix, trailingIcon, supportingText)
    val focus = LocalFocusManager.current
    BasicTextField(
        value,
        onValueChange,
        // Esc leaves the field; only a second Esc steps back out of the screen.
        modifier.width(DEFAULT_WIDTH).onKeyEvent { event ->
            val leave = event.key == Key.Escape && event.type == KeyEventType.KeyDown
            if (leave) focus.clearFocus()
            leave
        }.confirmedByEnter(onConfirm),
        enabled = enabled,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
        keyboardOptions = onConfirm?.let { keyboardOptions.copy(imeAction = ImeAction.Done) } ?: keyboardOptions,
        keyboardActions = onConfirm?.let { confirm -> KeyboardActions(onDone = { confirm() }) } ?: keyboardActions,
        singleLine = singleLine,
        minLines = minLines,
        visualTransformation = visualTransformation,
        interactionSource = interaction,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { text -> Decoration(around, value.isEmpty(), line, isError, tall, text) },
    )
}

/**
 * A field of several lines whose cursor and selection are the screen's to read and set. [overlay] is composed over the
 * text, in its coordinates, for what follows the cursor or the text.
 */
@Suppress("LongParameterList") // the parts of the field of text that the description needs
@Composable
fun OutlinedTextArea(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    minLines: Int = 1,
    tall: Boolean = false,
    textModifier: Modifier = Modifier,
    overlay: @Composable () -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val line = if (focused) colors.primary else colors.outline
    val focus = LocalFocusManager.current
    BasicTextField(
        value,
        onValueChange,
        modifier.width(DEFAULT_WIDTH).onKeyEvent { event ->
            val leave = event.key == Key.Escape && event.type == KeyEventType.KeyDown
            if (leave) focus.clearFocus()
            leave
        },
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
        minLines = minLines,
        visualTransformation = visualTransformation,
        onTextLayout = onTextLayout,
        interactionSource = interaction,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { text ->
            Decoration(Around(null, null, null, null, null), value.text.isEmpty(), line, false, tall) {
                Box(textModifier) {
                    text()
                    overlay()
                }
            }
        },
    )
}

private fun Modifier.confirmedByEnter(confirm: (() -> Unit)?): Modifier = if (confirm == null) {
    this
} else {
    onPreviewKeyEvent { event ->
        val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
        // Released too, or the key reaches what is under the dialog that just closed.
        if (enter && event.type == KeyEventType.KeyDown) confirm()
        enter
    }
}

@Composable
private fun Decoration(
    around: Around,
    empty: Boolean,
    line: Color,
    isError: Boolean,
    tall: Boolean,
    text: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        around.label?.let { Quiet(colors.onSurfaceVariant, it) }
        val box = if (tall) Modifier.weight(1f) else Modifier
        // A button at the end is already as tall as the field, which does not grow when it shows up.
        val inset = if (around.trailingIcon == null) Space.xs else 0.dp
        FieldBox(line, box, if (tall) Alignment.Top else Alignment.CenterVertically, inset) {
            Box(Modifier.weight(1f)) {
                if (empty) around.placeholder?.let { Quiet(colors.onSurfaceVariant, it) }
                text()
            }
            around.suffix?.let { Quiet(colors.onSurfaceVariant, it) }
            around.trailingIcon?.invoke()
        }
        around.supportingText?.let { Quiet(if (isError) colors.error else colors.onSurfaceVariant, it) }
    }
}

@Composable
private fun FieldBox(
    line: Color,
    modifier: Modifier,
    alignment: Alignment.Vertical,
    inset: Dp,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, CONTROL_SHAPE)
            .border(
                1.dp,
                line,
                CONTROL_SHAPE,
            ).heightIn(min = TOUCH_TARGET).padding(horizontal = 10.dp, vertical = inset),
        verticalAlignment = alignment,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** Text around a field, smaller than what is typed in it. */
@Composable
private fun Quiet(color: Color, content: @Composable () -> Unit) {
    val style = MaterialTheme.typography.bodySmall.copy(color = color)
    CompositionLocalProvider(
        LocalTextStyle provides style,
        androidx.compose.material3.LocalContentColor provides color,
        content = content,
    )
}
