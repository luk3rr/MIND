/*
 * Filename: CadernoScreen.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.ErrorEntry
import com.luk3rr.mind.core.contract.ErrorsList
import com.luk3rr.mind.ui.CardMarkdown
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlinx.coroutines.launch

private const val ALL_TOPICS = "Todos os tópicos"

/** The error notebook: what was got wrong, by topic, with ways to redo the questions and study the cards. */
@Composable
fun CadernoScreen(
    model: CadernoModel,
    onRedo: suspend () -> Unit,
    onStudy: () -> Unit,
    newItem: (@Composable () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(model, LocalDataRevision.current) { model.load() }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Caderno de erros",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag(SCREEN_TITLE_TAG),
            )
            newItem?.invoke()
        }
        when (val state = model.state) {
            CadernoState.Loading -> Text("Carregando…", color = MaterialTheme.colorScheme.onSurfaceVariant)

            CadernoState.Empty ->
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        "Nenhum erro por enquanto. Erre uma questão ou avalie um card com \"Errei\".",
                        Modifier.padding(24.dp).testTag("caderno-empty"),
                    )
                }

            is CadernoState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)

            is CadernoState.Ready -> Ready(model, state.list, scope, onRedo, onStudy)
        }
    }
}

@Composable
private fun Ready(
    model: CadernoModel,
    list: ErrorsList,
    scope: kotlinx.coroutines.CoroutineScope,
    onRedo: suspend () -> Unit,
    onStudy: () -> Unit,
) {
    val counts = list.counts
    Text(
        "${counts.total} erros · ${counts.fromQuestions} de questões · ${counts.failedCards} cards errados",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("caderno-counts"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TopicChip(ALL_TOPICS, model.topicId == null, "topic-all") { scope.launch { model.filter(null) } }
        list.topics.forEach { topic ->
            TopicChip(topic.name, model.topicId == topic.id, "topic-${topic.id}") {
                scope.launch { model.filter(topic.id) }
            }
        }
    }
    Entries(model, list.entries)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            { scope.launch { onRedo() } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("redo-questions"),
            enabled =
            model.toRedo > 0,
        ) {
            Text("Refazer questões que errei (${model.toRedo})")
        }
        OutlinedButton(onStudy, Modifier.heightIn(min = TOUCH_TARGET).testTag("study-notebook")) {
            Text("Estudar os cards do caderno")
        }
    }
}

/** The mistakes of the topic that is chosen, searched and in pages. */
@Composable
private fun Entries(model: CadernoModel, entries: List<ErrorEntry>) {
    ListSearch(model.position, entries.size, "Buscar nos erros", "caderno-search")
    val slice = model.position.slice(entries) { "${it.front} ${it.topic.orEmpty()} ${it.sourceTitle}" }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (entries.isEmpty()) Text("Nenhum erro neste tópico.")
            slice.items.forEach { Entry(it) }
        }
    }
    Pager(model.position, slice)
}

@Composable
private fun TopicChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val border = if (selected) 2.dp else 1.dp
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    OutlinedButton(
        onClick,
        Modifier.heightIn(min = TOUCH_TARGET).testTag(tag),
        border = androidx.compose.foundation.BorderStroke(border, color),
    ) { Text(label) }
}

@Composable
private fun Entry(entry: ErrorEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CardMarkdown(entry.front)
        val parts =
            listOfNotNull(
                entry.topic,
                if (entry.fromQuestion) "feito de uma questão" else null,
                if (entry.failures > 0) "${entry.failures} ${if (entry.failures == 1) "erro" else "erros"}" else null,
                if (entry.imageCount ?: 0 > 0) "${entry.imageCount} imagens" else null,
            )
        Text(parts.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
        SeeInPdf(pdfTarget(entry.pdfSource), "see-pdf-entry-${entry.itemId}")
    }
}
