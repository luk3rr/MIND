/*
 * Filename: TopicosCard.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // The file is the card of topics; the actions are what it asks for.

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicStat
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

/** What the person is doing to a topic: renaming it, merging it into another or deleting it. */
internal sealed interface TopicAction {
    val topic: TopicInfo

    data class Rename(override val topic: TopicInfo) : TopicAction

    data class Merge(override val topic: TopicInfo) : TopicAction

    data class Delete(override val topic: TopicInfo) : TopicAction
}

/**
 * The topics of the workspace, each with how the answers went (from [figures]), the way to its items and the actions
 * to train, rename, merge and delete it.
 */
@Composable
fun TopicosCard(
    model: TopicsModel,
    figures: List<TopicStat>,
    canWrite: Boolean,
    onTrain: (TopicInfo) -> Unit = {},
    onSeeItems: (Int) -> Unit = {},
) {
    LaunchedEffect(model, LocalDataRevision.current) { model.load() }
    var action: TopicAction? by remember { mutableStateOf(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tópicos", style = MaterialTheme.typography.titleMedium)
            model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (model.topics.isEmpty()) {
                Text("Ainda não há tópicos neste workspace.", modifier = Modifier.testTag("topics-empty"))
            }
            ListSearch(model.position, model.topics.size, "Buscar tópicos", "topics-search")
            val slice = model.position.slice(model.topics) { it.name }
            val rows = slice.items.map { topic -> TopicRow(topic, figures.firstOrNull { it.topicId == topic.id }) } +
                listOfNotNull(figures.firstOrNull { it.topicId == null }?.let { TopicRow(null, it) })
            val handlers = TopicHandlers(canWrite, model.topics.size > 1, onTrain, onSeeItems) { action = it }
            if (rows.isNotEmpty()) TopicsTable(rows, handlers)
            Pager(model.position, slice)
        }
    }
    action?.let { TopicDialog(it, model) { action = null } }
}

private fun title(action: TopicAction) = when (action) {
    is TopicAction.Rename -> "Renomear tópico"
    is TopicAction.Merge -> "Mesclar tópico"
    is TopicAction.Delete -> "Apagar tópico"
}

private fun confirmLabel(action: TopicAction) = when (action) {
    is TopicAction.Rename -> "Salvar"
    is TopicAction.Merge -> "Mesclar"
    is TopicAction.Delete -> "Apagar"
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
    val confirm: () -> Unit = {
        scope.launch {
            problem = apply(action, model, name, target)
            if (problem == null) onClose()
        }
    }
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
                            onConfirm = confirm,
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
            DangerButton(
                confirm,
                Modifier.heightIn(min = TOUCH_TARGET).testTag("topic-confirm"),
                confirm = true,
                danger = action is TopicAction.Delete,
            ) { Text(confirmLabel(action)) }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}
