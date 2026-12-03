/*
 * Filename: StudyTab.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import kotlinx.coroutines.launch

private val RATING_LABELS =
    listOf(Rating.AGAIN to "Errei", Rating.HARD to "Difícil", Rating.GOOD to "Bom", Rating.EASY to "Fácil")

/** The study flow: data folder, workspaces, items and a card with the preview of each rating. */
@Composable
fun StudyTab(openCore: (String) -> CoreApi, defaultDataDir: String) {
    val model = remember { StudyModel(openCore, defaultDataDir) }
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (model.writerActive) WriterActiveBanner()
        model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        when (val screen = model.screen) {
            StudyScreen.Folder -> FolderScreen(model) { scope.launch { model.openFolder() } }

            is StudyScreen.Workspaces ->
                Listing("Workspaces", screen.list, { it.name }, { scope.launch { model.openWorkspace(it) } }) {
                    scope.launch { model.openFolder() }
                }

            is StudyScreen.Items ->
                Listing(
                    "Itens de ${screen.workspace.name}",
                    screen.list.filter { it.kind == "card" },
                    { "${it.id}. ${it.front.take(PREVIEW_CHARS)}" },
                    { scope.launch { model.showCard(screen.workspace, it.id) } },
                ) { scope.launch { model.back() } }

            is StudyScreen.Card -> CardScreen(screen, { rating -> scope.launch { model.rate(screen, rating) } }) {
                scope.launch { model.back() }
            }
        }
    }
}

private const val PREVIEW_CHARS = 80

@Composable
private fun FolderScreen(model: StudyModel, onOpen: () -> Unit) {
    Text("Pasta de dados do MIND (somente leitura)", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        value = model.dataDir,
        onValueChange = { model.dataDir = it },
        label = { Text("Pasta") },
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = onOpen) { Text("Abrir") }
}

@Composable
private fun <T> Listing(
    title: String,
    entries: List<T>,
    label: (T) -> String,
    onPick: (T) -> Unit,
    onBack: () -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    OutlinedButton(onClick = onBack) { Text("Voltar") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(entries) { entry ->
            Card(modifier = Modifier.fillMaxWidth().clickable { onPick(entry) }) {
                Text(label(entry), modifier = Modifier.padding(12.dp))
            }
        }
    }
}

@Composable
private fun CardScreen(screen: StudyScreen.Card, onRate: (Rating) -> Unit, onBack: () -> Unit) {
    val view: CardView = screen.view
    OutlinedButton(onClick = onBack) { Text("Voltar") }
    Text(view.topic ?: "Sem tópico", style = MaterialTheme.typography.labelLarge)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardMarkdown(view.front.joinToString("") { it.text })
            CardMarkdown(view.back.joinToString("") { it.text })
        }
    }
    Text(if (view.isNew) "Card novo" else "Card em estudo")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RATING_LABELS.forEach { (rating, label) ->
            OutlinedButton(onClick = { onRate(rating) }) { Text("$label: ${preview(view, rating)}") }
        }
    }
    screen.outcome?.let { (rating, outcome) ->
        val name = RATING_LABELS.first { it.first == rating }.second
        Text("Se avaliar \"$name\": próxima revisão em ${outcome.due} (não gravado)")
    }
}

private fun preview(view: CardView, rating: Rating): String = when (rating) {
    Rating.AGAIN -> view.previews.again
    Rating.HARD -> view.previews.hard
    Rating.GOOD -> view.previews.good
    Rating.EASY -> view.previews.easy
}
