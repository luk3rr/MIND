/*
 * Filename: ReadingOverlay.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.NameTip
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.rememberCutText
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

/** How much the page shows through the label of its number. */
private const val LABEL_ALPHA = 0.85f

private val BAR_SHAPE = RoundedCornerShape(8.dp)

/** What lies over the pages in the reading mode: the number of the page and, after a tap, the floating bar. */
@Composable
internal fun BoxScope.ReadingOverlay(model: ReaderModel, view: ReadingView, time: ReadingTime?) {
    val palette = LocalPalette.current
    Text(
        "${model.page} / ${model.total}",
        Modifier.align(Alignment.BottomEnd).padding(Space.m)
            .background(palette.frame.copy(alpha = LABEL_ALPHA), CircleShape)
            .padding(horizontal = Space.m, vertical = Space.xs).testTag("reading-page"),
        color = palette.text,
        style = MaterialTheme.typography.bodySmall,
    )
    if (!view.controls) return
    FlowRow(
        Modifier.align(Alignment.TopCenter).padding(Space.m).fillMaxWidth()
            .background(palette.frame, BAR_SHAPE).border(1.dp, palette.line, BAR_SHAPE)
            // A press between its buttons stays here instead of reaching the pages under it.
            .pointerInput(Unit) {}.padding(Space.s).testTag("reading-bar"),
        horizontalArrangement = Arrangement.spacedBy(Space.m, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        model.info?.let { DocumentName(it.title) }
        ReadingTimes(time, Modifier.fillMaxWidth())
        OutlinedButton(view::leave, Modifier.testTag("reading-leave")) { Text("‹ Sair do modo leitura") }
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PageField(model)
            Text("de ${model.total}", color = palette.muted)
        }
        PdfMenu()
        OutlinedButton(view::toggleFocus, Modifier.testTag("reading-focus")) {
            Text(if (view.focus) "Foco: ligado" else "Foco: desligado")
        }
    }
}

/** The name of the document, on a line of its own; a cut one is shown whole by a tip. */
@Composable
private fun DocumentName(name: String) {
    val cut = rememberCutText(name)
    NameTip(name, cut, Modifier.fillMaxWidth()) {
        Text(
            name,
            Modifier.fillMaxWidth().testTag("reading-title"),
            color = LocalPalette.current.text,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = cut::read,
        )
    }
}

/** The button that enters the reading mode, in the header of the reader. */
@Composable
internal fun ReadingButton(view: ReadingView, enabled: Boolean, keyboardHints: Boolean, short: Boolean = false) {
    OutlinedButton(view::toggle, Modifier.testTag("reading-enter"), enabled = enabled) {
        Text(if (short) "Leitura" else withKey("Modo leitura", "F", keyboardHints))
    }
}
