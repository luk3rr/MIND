/*
 * Filename: ReaderPanel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val SHOWN_LINES = 3

@Composable
private fun Choice(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag), enabled = enabled) { Text(label) }
}

/** What can be done with the rectangle marked on a page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectionPanel(model: ReaderModel, novo: NovoItemModel, canWrite: Boolean) {
    val selection = model.selection
    val picked = selection.picked
    if (picked == null) {
        if (selection.active) Text("Arraste sobre a página para marcar um trecho ou uma figura.")
        return
    }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    Card(Modifier.fillMaxWidth().testTag("selection-panel")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                picked.text.ifEmpty { "Nenhum texto nesta área; você pode recortá-la como imagem." },
                Modifier.testTag("selection-text"),
                maxLines = SHOWN_LINES,
                overflow = TextOverflow.Ellipsis,
            )
            selection.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val picture = selection.picture
                if (picture == null) {
                    val written = picked.text.isNotEmpty()
                    Choice("Criar card do trecho", "selection-card", canWrite && written) {
                        scope.launch { novo.startFromPassage(model.target.materialId, picked.page, picked.text) }
                    }
                    Choice("Gerar com o modelo", "selection-generate", canWrite && written) {
                        model.startGeneration(picked)
                    }
                    Choice("Copiar texto", "selection-copy", written) {
                        clipboard.setText(AnnotatedString(picked.text))
                    }
                    Choice("Recortar imagem", "selection-cut", canWrite) { scope.launch { selection.cut() } }
                } else {
                    Text("Imagem guardada.")
                    Choice("Card com a imagem", "cut-card") {
                        scope.launch { novo.startWithPicture(false, picture.hash) }
                    }
                    Choice("Questão com a imagem", "cut-question") {
                        scope.launch { novo.startWithPicture(true, picture.hash) }
                    }
                    Choice("Anexar a um item", "cut-attach", canWrite) { selection.startAttaching() }
                }
                TextButton(selection::clear, Modifier.testTag("selection-dismiss")) { Text("Fechar") }
            }
        }
    }
}

/** The dialog that is up over the reader: the form of a new item, the generation or the choice of an item. */
@Composable
internal fun ReaderDialogs(model: ReaderModel, novo: NovoItemModel, scope: CoroutineScope) {
    val generation = model.generation
    if (novo.open) {
        NovoItemDialog(novo)
    } else if (generation != null) {
        SelectionGenerationDialog(
            generation,
            scope,
            onEdit = { row ->
                scope.launch {
                    novo.startFromDraft(row.suggestion, generation.materialId, generation.page) { input, created ->
                        generation.saved(row.id, input, created)
                    }
                }
            },
            onClose = model::closeGeneration,
        )
    } else {
        model.selection.attachment?.let {
            PictureAttachmentDialog(it, model.selection::finishAttaching, model.selection::stopAttaching)
        }
    }
}
