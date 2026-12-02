/*
 * Filename: TopicosCard.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.TopicInfo
import kotlinx.coroutines.launch

private val TOUCH_TARGET = 48.dp

/** What the person is doing to a topic: renaming it, merging it into another or deleting it. */
private sealed interface TopicAction {
    val topic: TopicInfo

    data class Rename(override val topic: TopicInfo) : TopicAction

    data class Merge(override val topic: TopicInfo) : TopicAction

    data class Delete(override val topic: TopicInfo) : TopicAction
}

/** The topics of the workspace, each with the actions to rename, merge and delete it. */
@Composable
fun TopicosCard(model: TopicsModel, canWrite: Boolean, onTrain: (TopicInfo) -> Unit = {}) {
    LaunchedEffect(model) { model.load() }
    var action: TopicAction? by remember { mutableStateOf(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tópicos", style = MaterialTheme.typography.titleMedium)
            model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (model.topics.isEmpty()) {
                Text("Ainda não há tópicos neste workspace.", modifier = Modifier.testTag("topics-empty"))
            }
            model.topics.forEach { topic ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${topic.name} · ${topic.cards} cards · ${topic.questions} questões")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TopicButton("Treinar", "train-${topic.id}", canWrite) { onTrain(topic) }
                        TopicButton("Renomear", "rename-${topic.id}", canWrite) { action = TopicAction.Rename(topic) }
                        TopicButton("Mesclar", "merge-${topic.id}", canWrite && model.topics.size > 1) {
                            action = TopicAction.Merge(topic)
                        }
                        TopicButton("Excluir", "delete-${topic.id}", canWrite) { action = TopicAction.Delete(topic) }
                    }
                }
            }
        }
    }
    action?.let { TopicDialog(it, model) { action = null } }
}

@Composable
private fun TopicButton(label: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag), enabled = enabled) { Text(label) }
}

private fun title(action: TopicAction) = when (action) {
    is TopicAction.Rename -> "Renomear tópico"
    is TopicAction.Merge -> "Mesclar tópico"
    is TopicAction.Delete -> "Excluir tópico"
}

private fun confirmLabel(action: TopicAction) = when (action) {
    is TopicAction.Rename -> "Salvar"
    is TopicAction.Merge -> "Mesclar"
    is TopicAction.Delete -> "Excluir"
}

/** Makes the change the dialog asked for; the message says why it was refused, `null` when it was made. */
private suspend fun apply(action: TopicAction, model: TopicsModel, name: String, target: TopicInfo?): String? =
    when (action) {
        is TopicAction.Rename -> model.rename(action.topic.id, name)
        is TopicAction.Merge -> target?.let { model.merge(action.topic.id, it.id) }
        is TopicAction.Delete -> model.delete(action.topic.id)
    }

@Composable
private fun MergeTargets(
    action: TopicAction.Merge,
    topics: List<TopicInfo>,
    target: TopicInfo?,
    onPick: (TopicInfo) -> Unit,
) {
    Text("Mesclar \"${action.topic.name}\" em:")
    topics.filter { it.id != action.topic.id }.forEach { other ->
        val chosen = target?.id == other.id
        OutlinedButton(
            { onPick(other) },
            Modifier.fillMaxWidth().heightIn(min = TOUCH_TARGET).testTag("target-${other.id}"),
            border = BorderStroke(
                if (chosen) 2.dp else 1.dp,
                if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            ),
        ) { Text(other.name) }
    }
}

@Composable
private fun TopicDialog(action: TopicAction, model: TopicsModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember(action) { mutableStateOf(action.topic.name) }
    var target by remember(action) { mutableStateOf(model.topics.firstOrNull { it.id != action.topic.id }) }
    var problem: String? by remember(action) { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title(action)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (action) {
                    is TopicAction.Rename ->
                        OutlinedTextField(
                            name,
                            { name = it },
                            label = { Text("Nome do tópico") },
                            singleLine = true,
                            modifier = Modifier.testTag("topic-name"),
                        )

                    is TopicAction.Merge -> MergeTargets(action, model.topics, target) { target = it }

                    is TopicAction.Delete -> Text("Os itens ficam sem tópico. Essa ação não pode ser desfeita.")
                }
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("topic-error"))
                }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = apply(action, model, name, target)
                        if (problem == null) onClose()
                    }
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("topic-confirm"),
            ) { Text(confirmLabel(action)) }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
