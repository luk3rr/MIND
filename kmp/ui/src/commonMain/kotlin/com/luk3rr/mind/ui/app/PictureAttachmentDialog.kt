/*
 * Filename: PictureAttachmentDialog.kt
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val SHOWN_ITEMS = 50
private const val SHOWN_LINES = 2

/** Chooses the item and the field that receive a picture; [onDone] runs after it is saved. */
@Composable
internal fun PictureAttachmentDialog(model: PictureAttachment, onDone: () -> Unit, onClose: () -> Unit) {
    LaunchedEffect(model) { model.load() }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Anexar a um item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val chosen = model.chosen
                if (chosen == null) ItemChoice(model) else FieldChoice(model, chosen)
                model.problem?.let {
                    Text(it, Modifier.testTag("attach-problem"), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                { scope.launch { if (model.attach()) onDone() } },
                Modifier.testTag("attach-confirm"),
                enabled = model.field != null && !model.saving,
            ) { Text("Anexar") }
        },
        dismissButton = { TextButton(onClose, Modifier.testTag("attach-cancel")) { Text("Cancelar") } },
    )
}

@Composable
private fun ItemChoice(model: PictureAttachment) {
    val scope = rememberCoroutineScope()
    if (model.empty) {
        Text("Ainda não há itens para receber a imagem.")
        return
    }
    if (!model.loaded) return
    OutlinedTextField(
        model.query,
        { model.query = it },
        Modifier.fillMaxWidth().testTag("attach-query"),
        label = { Text("Procurar item") },
        singleLine = true,
    )
    val found = model.items
    found.take(SHOWN_ITEMS).forEach { item ->
        TextButton(
            { scope.launch { model.choose(item.id) } },
            Modifier.fillMaxWidth().heightIn(min = TOUCH_TARGET).testTag("attach-item-${item.id}"),
        ) {
            Text(item.front.ifBlank { "(só imagem)" }, maxLines = SHOWN_LINES, overflow = TextOverflow.Ellipsis)
        }
    }
    if (found.size > SHOWN_ITEMS) Text("Há mais itens; escreva um trecho para encontrá-los.")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldChoice(model: PictureAttachment, item: ReviewItem) {
    Text(item.front.ifBlank { "(só imagem)" }, maxLines = SHOWN_LINES, overflow = TextOverflow.Ellipsis)
    TextButton(model::chooseAnother, Modifier.testTag("attach-another")) { Text("Escolher outro item") }
    Text("Campo", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pictureFields(item).forEach {
            FilterChip(
                model.field == it.name,
                { model.field = it.name },
                { Text(it.label) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("attach-field-${it.name}"),
            )
        }
    }
}
