/*
 * Filename: RevisaoDialogs.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.luk3rr.mind.core.contract.BulkAction
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.ReviewDetail
import com.luk3rr.mind.core.contract.ReviewItem
import kotlinx.coroutines.launch

private val TOUCH_TARGET = 48.dp

/** Edits the text of an item, its topic and, for a question, its options and the right answer. */
@Composable
internal fun EditDialog(item: ReviewItem, model: RevisaoModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val question = item.kind == "question"
    // True/false statements always read Certo/Errado: only the verdict can change.
    val optionsEditable = question && item.subtype != "certo_errado"
    var front by remember(item.id) { mutableStateOf(item.front) }
    var back by remember(item.id) { mutableStateOf(item.back) }
    var topic by remember(item.id) { mutableStateOf(item.topic.orEmpty()) }
    var answer by remember(item.id) { mutableStateOf(item.answer.orEmpty()) }
    val options = remember(item.id) { mutableStateListOf<FeedbackOption>().apply { addAll(item.options) } }
    var problem: String? by remember(item.id) { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Editar item") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Field(if (question) "Enunciado" else "Frente", front, "edit-front") { front = it }
                Field(if (question) "Comentário" else "Verso", back, "edit-back") { back = it }
                Field("Tópico", topic, "edit-topic", singleLine = true) { topic = it }
                if (question) {
                    QuestionFields(options, optionsEditable, answer) { answer = it }
                }
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("edit-error"))
                }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = model.edit(
                            item,
                            front,
                            back,
                            topic,
                            if (optionsEditable) options.toList() else null,
                            if (question) answer else null,
                        )
                        if (problem == null) onClose()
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
internal fun TopicDialog(model: RevisaoModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var topic by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Tópico dos itens selecionados") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Deixe vazio para tirar o tópico dos itens.")
                Field("Tópico", topic, "bulk-topic-text", singleLine = true) { topic = it }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        model.bulk(BulkAction.TOPIC, topic.ifBlank { null })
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
