/*
 * Filename: RevisaoDialogs.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // the file is about the dialog, not the state it keeps

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ReviewDetail
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

/** What the person has typed in the edit dialog of one item. */
internal class EditState(item: ReviewItem) {
    var front by mutableStateOf(item.front)
    var back by mutableStateOf(item.back)
    var topic by mutableStateOf(item.topic.orEmpty())
    var answer by mutableStateOf(item.answer.orEmpty())
    val options = mutableStateListOf<FeedbackOption>().apply { addAll(item.options) }
    var images by mutableStateOf(item.images)
    var imagesChanged by mutableStateOf(false)
    var problem: String? by mutableStateOf(null)
    val help = HelpState()
}

/** The fields of the edit dialog: the texts, the pictures of each field, the topic and the options of a question. */
@Composable
private fun EditFields(item: ReviewItem, state: EditState) {
    val question = item.kind == "question"
    // True/false statements always read Certo/Errado: only the verdict can change.
    val optionsEditable = question && item.subtype != "certo_errado"
    val frontField = if (question) "statement" else "front"
    val backField = if (question) "explanation" else "back"
    PictureEditor(state.images, frontField, if (question) "enunciado" else "frente", {
        Field(if (question) "Enunciado" else "Frente", state.front, "edit-front") { state.front = it }
    }) {
        state.images = it
        state.imagesChanged = true
    }
    PictureEditor(state.images, backField, if (question) "comentário" else "verso", {
        Field(if (question) "Comentário" else "Verso", state.back, "edit-back") { state.back = it }
    }) {
        state.images = it
        state.imagesChanged = true
    }
    TopicField(state.topic, "edit-topic", "Tópico") { state.topic = it }
    if (question) {
        QuestionFields(state.options, optionsEditable, state.answer, { state.answer = it }) { key ->
            PictureEditor(state.images, "option.$key", "alternativa $key") {
                state.images = it
                state.imagesChanged = true
            }
        }
    }
    EditAssist(item, state)
    state.problem?.let {
        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("edit-error"))
    }
}

/** Edits the text and the pictures of an item, its topic and, for a question, its options and the right answer. */
@Composable
internal fun EditDialog(item: ReviewItem, onSave: suspend (ItemChanges) -> String?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val state = remember(item.id) { EditState(item) }
    val optionsEditable = item.kind == "question" && item.subtype != "certo_errado"
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Editar item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EditFields(item, state)
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        state.problem = onSave(
                            ItemChanges(
                                EditedText(state.front, state.back, state.topic),
                                if (optionsEditable) state.options.toList() else null,
                                if (item.kind == "question") state.answer else null,
                                if (state.imagesChanged) state.images else null,
                            ),
                        )
                        if (state.problem == null) onClose()
                    }
                },
                Modifier.testTag("edit-save"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

@Composable
private fun Field(label: String, value: String, tag: String, singleLine: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        singleLine = singleLine,
    )
}

/** Asks for the topic the selected items go to; empty takes the topic away. */
@Composable
internal fun TopicDialog(onApply: suspend (String?) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var topic by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Tópico dos itens selecionados") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Deixe vazio para tirar o tópico dos itens.")
                TopicField(topic, "bulk-topic-text", "Tópico") { topic = it }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        onApply(topic.ifBlank { null })
                        onClose()
                    }
                },
                Modifier.testTag("bulk-topic-confirm"),
            ) { Text("Aplicar") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

/** The text the item was made from, and the quote it points to. */
@Composable
internal fun SourceDialog(detail: ReviewDetail, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Trecho de origem") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val item = detail.item
                val where = listOfNotNull(item.sourceTitle.ifEmpty { null }, item.sourcePage?.let { "página $it" })
                if (where.isNotEmpty()) {
                    Text(where.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.quote.isNotBlank()) Text("\"${item.quote}\"", Modifier.testTag("source-quote"))
                Text(detail.sourceText ?: "O trecho não existe mais.", Modifier.testTag("source-text"))
            }
        },
        confirmButton = { TextButton(onClose, Modifier.testTag("source-close")) { Text("Fechar") } },
    )
}

/** The options of a question, editable unless the statement is certo/errado, and the choice of the right one. */
@Composable
private fun QuestionFields(
    options: androidx.compose.runtime.snapshots.SnapshotStateList<FeedbackOption>,
    editable: Boolean,
    answer: String,
    onAnswer: (String) -> Unit,
    pictures: @Composable (String) -> Unit,
) {
    options.forEachIndexed { index, option ->
        if (editable) {
            Field("Alternativa ${option.key}", option.text, "edit-option-${option.key}") {
                options[index] = option.copy(text = it)
            }
            Field("Por quê (${option.key})", option.why, "edit-why-${option.key}") {
                options[index] = option.copy(why = it)
            }
        } else {
            Text("${option.key}) ${option.text}")
        }
        pictures(option.key)
    }
    Text("Resposta correta")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach {
            FilterChip(
                selected = answer == it.key,
                onClick = { onAnswer(it.key) },
                label = { Text(it.key) },
                modifier = Modifier.heightIn(min = TOUCH_TARGET).testTag("edit-answer-${it.key}"),
            )
        }
    }
}
