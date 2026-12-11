/*
 * Filename: SelectionBar.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val BAR_WIDTH = 420.dp
private val BAR_GAP = 8.dp
private val GRIP_ROOM = 24.dp

/** A page that is a picture is read for a few seconds: the notice shows only when it takes longer than this. */
private const val SHOW_READING_AFTER_MS = 400L

@Composable
private fun Choice(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag), enabled = enabled) { Text(label) }
}

/** Where the text selected ends, in pixels of the area; `null` when its page is not on screen or not read. */
private fun textAnchor(model: ReaderModel): Pair<Float, Float>? {
    val chosen = model.selection.text?.takeUnless { it.isEmpty } ?: return null
    val frame = model.geometry.frameOf(chosen.end.page)
    val line = model.layouts[chosen.end.page]?.lines?.getOrNull(chosen.end.line)
    if (frame == null || line == null) return null
    val x = frame.left + line.edges[chosen.end.offset.coerceIn(0, line.text.length)].toFloat() * frame.scale
    return x to frame.top + (line.y + line.height).toFloat() * frame.scale
}

/** Where the area drawn ends, in pixels of the area; `null` when its page is not on screen. */
private fun areaAnchor(model: ReaderModel): Pair<Float, Float>? {
    val picked = model.selection.picked ?: return null
    val frame = model.geometry.frameOf(picked.page)
    val size = model.info?.pages?.getOrNull(picked.page - 1)
    if (frame == null || size == null) return null
    val area = picked.area
    val x = frame.left + (area.x * size.width).toFloat() * frame.scale
    return x to frame.top + ((area.y + area.height) * size.height).toFloat() * frame.scale
}

/** The place of the bar, in pixels of the area: below where the selection ends. */
private fun anchorOf(model: ReaderModel): Pair<Float, Float>? = textAnchor(model) ?: areaAnchor(model)

/** The notices over the pages ("reading the page", "no text here") and the bar of what can be done with a selection. */
@Composable
internal fun SelectionOverlay(
    model: ReaderModel,
    novo: NovoItemModel,
    canWrite: Boolean,
    keyboardHints: Boolean = true,
    /** Off in the reading mode, where every tap that asks for the floating bar would bring the notice too. */
    tellsWithoutText: Boolean = true,
) {
    Box(Modifier.fillMaxSize()) {
        ReadingNotices(model, keyboardHints, tellsWithoutText)
        SelectionBar(model, novo, canWrite)
    }
}

@Composable
private fun BoxScope.ReadingNotices(model: ReaderModel, keyboardHints: Boolean, tellsWithoutText: Boolean) {
    val waiting = model.waitingFor
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        late = false
        if (waiting != null) {
            delay(SHOW_READING_AFTER_MS)
            late = true
        }
    }
    if (waiting != null && late) {
        Card(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) {
            Text(
                "Lendo a página… (só na primeira vez)",
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("reader-reading"),
            )
        }
    }
    model.selection.withoutText?.takeIf { tellsWithoutText }?.let {
        Card(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) {
            Text(
                "Esta página não tem texto selecionável. " +
                    (if (keyboardHints) "Alt + arrastar" else "Segurar e arrastar") + " marca uma área para recortar.",
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("reader-no-text"),
            )
        }
    }
}

/** Below the grips of a selection made by touch, which must stay within reach. */
private fun gapBelow(model: ReaderModel, density: Float): Float =
    (if (model.touchSelection) BAR_GAP.value + GRIP_ROOM.value else BAR_GAP.value) * density

/** What can be done with the text selected or the area drawn: a bar just below where the selection ends. */
@Composable
private fun SelectionBar(model: ReaderModel, novo: NovoItemModel, canWrite: Boolean) {
    val selection = model.selection
    val passage = selection.passage
    val picked = selection.picked
    if (passage == null && (picked == null || !model.canGenerate)) return
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(IntSize.Zero) }
    val anchor = anchorOf(model)
    val geometry = model.geometry
    val gap = BAR_GAP.value * density
    val x = ((anchor?.first ?: 0f)).coerceIn(gap, maxOf(gap, geometry.areaWidth - size.width - gap))
    val y = (anchor?.second?.plus(gapBelow(model, density)) ?: (geometry.areaHeight - size.height - gap))
        .coerceIn(gap, maxOf(gap, geometry.areaHeight - size.height - gap))
    Box(Modifier.fillMaxSize()) {
        Card(
            Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.widthIn(max = BAR_WIDTH)
                .onSizeChanged { size = it }.testTag("selection-panel"),
        ) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val info = if (passage != null) {
                    "${passage.text.length} caracteres · ${passagePages(passage.firstPage, passage.lastPage)}"
                } else {
                    "área · p. ${picked?.page}"
                }
                Text(info, Modifier.testTag("selection-info"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (passage != null && passage.text.length > MAX_PASSAGE) {
                    Text(
                        "Trecho grande demais para gerar com o modelo (máx. $MAX_PASSAGE): reduza a seleção.",
                        Modifier.testTag("selection-too-long"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                selection.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val picture = selection.picture
                    if (!model.canGenerate) {
                        if (passage != null) CopyChoice(passage)
                    } else if (picture != null) {
                        PictureChoices(model, novo, canWrite)
                    } else {
                        if (passage != null) TextChoices(model, novo, passage, canWrite)
                        Choice("Recortar imagem", "selection-cut", canWrite) { scope.launch { selection.cut() } }
                    }
                    TextButton(selection::clear, Modifier.testTag("selection-dismiss")) { Text("Fechar") }
                }
            }
        }
    }
}

/** The only thing a book offers on a selection: its text goes to the clipboard. */
@Composable
private fun CopyChoice(passage: SelectedPassage) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    Choice("Copiar", "selection-copy") { scope.launch { clipboard.setClipEntry(textClip(passage.text)) } }
}

@Composable
private fun TextChoices(model: ReaderModel, novo: NovoItemModel, passage: SelectedPassage, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    CopyChoice(passage)
    Choice("Criar card do trecho", "selection-card", canWrite) {
        scope.launch {
            novo.startFromPassage(model.target.materialId, passage.firstPage, passage.text, passage.lastPage)
        }
    }
    Choice("Gerar com o modelo", "selection-generate", canWrite && passage.text.length <= MAX_PASSAGE) {
        model.startGeneration(passage)
    }
}

@Composable
private fun PictureChoices(model: ReaderModel, novo: NovoItemModel, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    val selection = model.selection
    val picture = selection.picture ?: return
    Text("Imagem guardada.")
    Choice("Card com a imagem", "cut-card") { scope.launch { novo.startWithPicture(false, picture.hash) } }
    Choice("Questão com a imagem", "cut-question") { scope.launch { novo.startWithPicture(true, picture.hash) } }
    Choice("Anexar a um item", "cut-attach", canWrite) { selection.startAttaching() }
}
