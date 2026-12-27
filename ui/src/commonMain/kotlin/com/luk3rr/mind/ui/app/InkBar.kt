/*
 * Filename: InkBar.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowColumn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Slider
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.reader.INK_ALPHAS
import com.luk3rr.mind.ui.reader.INK_GLOWS
import com.luk3rr.mind.ui.reader.INK_SECONDS
import com.luk3rr.mind.ui.reader.INK_WIDTHS
import com.luk3rr.mind.ui.reader.InkState
import com.luk3rr.mind.ui.reader.InkTool
import com.luk3rr.mind.ui.theme.InkColors
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlin.math.roundToInt

private val BAR_SHAPE = RoundedCornerShape(6.dp)
private val SWATCH = 30.dp
private val DOT = 18.dp
private val PANEL_WIDTH = 270.dp
private const val PERCENT = 100

private val TOOLS = listOf(
    Triple(InkTool.PEN, InkIcon.PEN, "Caneta"),
    Triple(InkTool.HIGHLIGHTER, InkIcon.HIGHLIGHTER, "Marca-texto"),
    Triple(InkTool.RECTANGLE, InkIcon.RECTANGLE, "Retângulo"),
    Triple(InkTool.ELLIPSE, InkIcon.ELLIPSE, "Elipse"),
    Triple(InkTool.TRIANGLE, InkIcon.TRIANGLE, "Triângulo"),
    Triple(InkTool.ERASER, InkIcon.ERASER, "Borracha"),
    Triple(InkTool.SELECT, InkIcon.SELECT, "Selecionar"),
)

/**
 * The floating bar of the drawing, at the right of the pages: its tools while writing. In the reading mode, which has
 * no toolbar, it also has the button that starts and ends the writing, and only that one while not writing; then it
 * comes and goes with the bar at the top.
 */
@Composable
internal fun BoxScope.InkBar(ink: InkState, page: Int, view: ReadingView, keyboardHints: Boolean) {
    val reading = view.reading
    val wanted = ink.writing || (reading && view.controls)
    if (!ink.allowed || !wanted) return
    var styling by remember { mutableStateOf(false) }
    Row(
        Modifier.align(Alignment.CenterEnd).padding(Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (styling && ink.writing) StylePanel(ink)
        @OptIn(ExperimentalLayoutApi::class)
        FlowColumn(
            Modifier.floating().testTag("ink-bar"),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            if (reading) {
                val hint = withKey("Escrever", "A", keyboardHints)
                IconAction(InkIcon.WRITE, "Escrever", "ink-write", hint, chosen = ink.writing) { ink.toggleWriting() }
            }
            if (!ink.writing) return@FlowColumn
            TOOLS.forEach { (tool, icon, name) ->
                IconAction(icon, name, "ink-${tool.name.lowercase()}", name, chosen = ink.settings.tool == tool) {
                    ink.choose(tool)
                }
            }
            OutlinedButton(
                { styling = !styling },
                Modifier.testTag("ink-style").semantics { contentDescription = "Cor e traço" },
            ) {
                Box(Modifier.size(DOT).background(InkColors.of(ink.settings.style().color), CircleShape))
            }
            val undo = withKey("Desfazer", "Ctrl+Z", keyboardHints)
            IconAction(InkIcon.UNDO, "Desfazer", "ink-undo", undo, enabled = ink.canUndo, onClick = ink::undo)
            val redo = withKey("Refazer", "Ctrl+Shift+Z", keyboardHints)
            IconAction(InkIcon.REDO, "Refazer", "ink-redo", redo, enabled = ink.canRedo, onClick = ink::redo)
            IconAction(InkIcon.CLEAR, "Limpar a página", "ink-clear", "Limpar a página") { ink.clearPage(page) }
            if (ink.selection != null) {
                OutlinedButton(ink::deleteSelection, Modifier.testTag("ink-delete")) {
                    Text(withKey("Apagar", "Delete", keyboardHints), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun Modifier.floating(): Modifier {
    val palette = LocalPalette.current
    return background(palette.frame, BAR_SHAPE).border(1.dp, palette.line, BAR_SHAPE)
        // A press between its buttons stays here instead of reaching the pages under it.
        .pointerInput(Unit) {}.padding(Space.xs)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IconAction(
    icon: InkIcon,
    name: String,
    tag: String,
    hint: String,
    chosen: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val modifier = Modifier.testTag(tag).semantics {
        contentDescription = name
        selected = chosen
    }
    // The icon says nothing to who does not know it: its name shows under the pointer and on a long press.
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(hint) } },
        state = rememberTooltipState(),
    ) {
        if (chosen) {
            Button(onClick, modifier, enabled) { InkIconImage(icon) }
        } else {
            OutlinedButton(onClick, modifier, enabled) { InkIconImage(icon) }
        }
    }
}

/** The color and the line of the tool in hand, and the temporary ink. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StylePanel(ink: InkState) {
    val settings = ink.settings
    val style = settings.style()
    var custom by remember { mutableStateOf(false) }
    Column(
        Modifier.width(PANEL_WIDTH).floating().verticalScroll(rememberScrollState()).padding(Space.s)
            .testTag("ink-style-panel"),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            InkColors.offered.forEach { color -> Swatch(ink, color) }
        }
        OutlinedButton({ custom = !custom }, Modifier.testTag("ink-custom")) { Text("Outra cor") }
        if (custom) CustomColor(ink)
        Setting("Espessura: ${style.width.roundToInt()}", style.width, INK_WIDTHS, "ink-width") { value ->
            settings.restyle { copy(width = value) }
        }
        Setting("Opacidade: ${(style.alpha * PERCENT).roundToInt()}%", style.alpha, INK_ALPHAS, "ink-alpha") { value ->
            settings.restyle { copy(alpha = value) }
        }
        Setting("Brilho: ${style.glow.roundToInt()}", style.glow, INK_GLOWS, "ink-glow") { value ->
            settings.restyle { copy(glow = value) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(settings.temporary, { settings.temporary = it }, Modifier.testTag("ink-temporary"))
            Text("Tinta temporária")
        }
        if (settings.temporary) {
            Setting(
                "Some após: ${settings.seconds} s",
                settings.seconds.toFloat(),
                INK_SECONDS.first.toFloat()..INK_SECONDS.last.toFloat(),
                "ink-seconds",
            ) { settings.seconds = it.roundToInt() }
        }
    }
}

@Composable
private fun Swatch(ink: InkState, color: Int) {
    val chosen = ink.settings.style().color == color
    val ring = if (chosen) MaterialTheme.colorScheme.primary else LocalPalette.current.line
    Box(
        Modifier.size(SWATCH).border(if (chosen) 3.dp else 1.dp, ring, CircleShape).padding(Space.xs)
            .background(InkColors.of(color), CircleShape)
            .clickable { ink.settings.restyle { copy(color = color) } }
            .testTag("ink-color-${color.toString(radix = 16)}")
            .semantics {
                contentDescription = "Cor #${color.toString(radix = 16).padStart(6, '0')}"
                selected = chosen
            },
    )
}

@Composable
private fun CustomColor(ink: InkState) {
    var hue by remember { mutableStateOf(0f) }
    var light by remember { mutableStateOf(1f) }
    fun use() = ink.settings.restyle { copy(color = InkColors.hue(hue, light)) }
    Setting("Matiz", hue, 0f..360f, "ink-hue") {
        hue = it
        use()
    }
    Setting("Claridade", light, 0f..1f, "ink-light") {
        light = it
        use()
    }
}

@Composable
private fun Setting(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    tag: String,
    change: (Float) -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Slider(value, change, Modifier.testTag(tag), valueRange = range)
    }
}
