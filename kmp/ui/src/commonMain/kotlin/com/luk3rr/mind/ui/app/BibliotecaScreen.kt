/*
 * Filename: BibliotecaScreen.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small composable per part of the library

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val PERCENT = 100
private const val WORK_POLL_MS = 500L

/** "PDF, Word, Markdown ou texto": the kinds of file that can be added. */
private fun addable(extensions: List<String>): String {
    val kinds = listOfNotNull("PDF".takeIf { "pdf" in extensions }, "Word".takeIf { "docx" in extensions })
    return (kinds + "Markdown").joinToString(", ") + " ou texto"
}

/** The kind of a material, as the person knows it. */
internal fun kindLabel(kind: String) = when (kind) {
    "pdf" -> "PDF"
    "docx" -> "Word"
    "markdown" -> "Markdown"
    "text" -> "Texto"
    "web" -> "Página da web"
    else -> kind
}

/** "1 trecho", "4 trechos". */
internal fun chunksText(count: Int) = if (count == 1) "1 trecho" else "$count trechos"

/** Where a material is: ready, still importing or failed. */
internal fun statusLabel(material: MaterialView) = when (material.status) {
    "indexed" -> "Pronto" + (material.ocrConfidence?.let { " · OCR ${it.roundToInt()}%" } ?: "")
    "failed" -> "Falhou: ${material.errorDetail ?: "não foi possível ler o arquivo"}"
    else -> "Importando" + (material.progress?.let { " (${(it * PERCENT).toInt()}%)" } ?: "")
}

internal fun analysisLabel(material: MaterialView): String = when (material.analysis.state) {
    AnalysisState.NONE -> "Não analisado"

    AnalysisState.ANALYZING ->
        "Analisando" +
            (material.analysis.progress?.let { " (${(it * PERCENT).toInt()}%)" } ?: "")

    AnalysisState.DONE -> "Analisado"

    AnalysisState.FAILED -> "A análise falhou" + (material.analysis.errorDetail?.let { ": $it" } ?: "")

    AnalysisState.PAUSED -> "Análise pausada (limite do mês)"
}

/** What the person is doing to a material. */
private sealed interface Action {
    data class Rename(val material: MaterialView) : Action

    data class Subject(val material: MaterialView) : Action

    data class Delete(val material: MaterialView) : Action

    data object AddPage : Action
}

/** The library: the materials of the workspace, a search over their text and the way into their chunks. */
@Composable
fun BibliotecaScreen(model: BibliotecaModel, canWrite: Boolean, pretests: LibraryPretests = LibraryPretests()) {
    LaunchedEffect(model) { if (!model.loaded) model.load() }
    LaunchedEffect(model.working) {
        while (model.working) {
            delay(WORK_POLL_MS)
            model.load()
        }
    }
    when (val view = model.view) {
        LibraryView.Materials -> Materials(model, canWrite, pretests)
        is LibraryView.Chunks -> TrechosScreen(model, view, canWrite)
        is LibraryView.Results -> ResultsScreen(model, view)
    }
}

@Composable
private fun Materials(model: BibliotecaModel, canWrite: Boolean, pretests: LibraryPretests) {
    val scope = rememberCoroutineScope()
    var action: Action? by remember { mutableStateOf(null) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Biblioteca",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.testTag(SCREEN_TITLE_TAG),
        )
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        model.addNotice?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("library-add-notice")) }
        SearchBox(model, scope)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AddFile(model, canWrite, scope)
            if (canWrite && model.readsWebPages) {
                OutlinedButton(
                    { action = Action.AddPage },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("library-add-page"),
                ) { Text("Adicionar página da web") }
            }
        }
        if (model.loaded && model.materials.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    "Nenhum material ainda. Adicione um arquivo ou uma página da web para começar a gerar cards.",
                    Modifier.padding(24.dp).testTag("library-empty"),
                )
            }
        }
        ListSearch(model.materialsPosition, model.materials.size, "Filtrar materiais", "materials-search")
        if (model.materials.size > 1) SortButton(model)
        val slice = model.materialsPosition.slice(model.orderedMaterials) { "${it.title} ${it.kind} ${it.filename}" }
        slice.items.forEach { MaterialCard(it, model, canWrite, pretests) { chosen -> action = chosen } }
        Pager(model.materialsPosition, slice)
        if (canWrite) ImagesCard(model, scope)
    }
    action?.let { MaterialDialog(it, model) { action = null } }
}

@Composable
private fun AddFile(model: BibliotecaModel, canWrite: Boolean, scope: CoroutineScope) {
    val chooser = LocalFileChooser.current
    if (!canWrite || chooser == null) return
    OutlinedButton(
        { scope.launch { chooser(model.extensions)?.let { model.addFile(it) } } },
        Modifier.heightIn(min = TOUCH_TARGET).testTag("library-add"),
    ) { Text("Adicionar arquivo (${addable(model.extensions)})") }
}

@Composable
internal fun SearchBox(model: BibliotecaModel, scope: CoroutineScope) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            model.query,
            { model.query = it },
            Modifier.weight(1f).testTag("library-query"),
            label = { Text("Buscar nos materiais") },
            singleLine = true,
        )
        Button(
            { scope.launch { model.search() } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("library-search"),
            enabled = model.query.isNotBlank(),
        ) { Text("Buscar") }
    }
}

@Composable
private fun MaterialCard(
    material: MaterialView,
    model: BibliotecaModel,
    canWrite: Boolean,
    pretests: LibraryPretests,
    onAction: (Action) -> Unit,
) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth().testTag("material-${material.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(material.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "${kindLabel(material.kind)} · ${chunksText(material.chunkCount)} · ${statusLabel(material)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Disciplina: ${material.subject.value} · ${analysisLabel(material)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PretestOffer(material, canWrite, pretests)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    { scope.launch { model.openChunks(material) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("chunks-${material.id}"),
                    enabled = material.chunkCount > 0,
                ) { Text("Ver trechos") }
                ReadButtons(material)
                if (model.opensOriginals) {
                    OutlinedButton(
                        { scope.launch { model.openOriginal(material.id) } },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("original-${material.id}"),
                    ) { Text("Abrir original") }
                }
                AnalyzeButton(material, model, canWrite, scope)
                OutlinedButton(
                    { onAction(Action.Rename(material)) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("rename-${material.id}"),
                    enabled = canWrite,
                ) { Text("Renomear") }
                OutlinedButton(
                    { onAction(Action.Subject(material)) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("subject-${material.id}"),
                    enabled = canWrite,
                ) { Text("Disciplina") }
                OutlinedButton(
                    { onAction(Action.Delete(material)) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("delete-material-${material.id}"),
                    enabled = canWrite,
                ) { Text("Apagar") }
            }
        }
    }
}

/** Asks for the analysis of a material that has none, or that did not end. */
@Composable
private fun ReadButtons(material: MaterialView) {
    if (material.kind != "pdf") return
    val open = listOf(
        Triple(LocalPdfReader.current, "read", "Ler"),
        Triple(LocalPdfWindow.current, "read-window", "Ler em nova janela"),
    )
    open.forEach { (reader, tag, label) ->
        if (reader != null) {
            OutlinedButton(
                { reader(ReaderTarget(material.id)) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-${material.id}"),
            ) { Text(label) }
        }
    }
}

@Composable
private fun AnalyzeButton(material: MaterialView, model: BibliotecaModel, canWrite: Boolean, scope: CoroutineScope) {
    val label = when (material.analysis.state) {
        AnalysisState.NONE -> "Analisar"
        AnalysisState.FAILED, AnalysisState.PAUSED -> "Analisar de novo"
        AnalysisState.ANALYZING, AnalysisState.DONE -> return
    }
    if (material.status != "indexed") return
    OutlinedButton(
        { scope.launch { model.analyze(material.id) } },
        Modifier.heightIn(min = TOUCH_TARGET).testTag("analyze-${material.id}"),
        enabled = canWrite,
    ) { Text(label) }
}

/** What a dialog says and starts with, for each thing the person can do to a material. */
private class Spec(val title: String, val initial: String, val label: String?, val note: String, val confirm: String)

private fun specOf(action: Action): Spec = when (action) {
    Action.AddPage -> ADD_PAGE

    is Action.Rename -> Spec("Renomear material", action.material.title, "Nome", "", "Salvar")

    is Action.Subject ->
        Spec(
            "Disciplina do material",
            action.material.subject.informed.orEmpty(),
            "Disciplina",
            "Deixe vazio para voltar à disciplina que a análise encontrou " +
                "(${action.material.subject.inferred ?: "nenhuma"}).",
            "Salvar",
        )

    is Action.Delete ->
        Spec(
            "Apagar material",
            "",
            null,
            "Apagar \"${action.material.title}\" remove o material e seus ${chunksText(action.material.chunkCount)}. " +
                "Os cards e as questões que vieram dele continuam, e isso não pode ser desfeito.",
            "Apagar",
        )
}

private val ADD_PAGE = Spec(
    "Adicionar página da web",
    "",
    "Endereço (http:// ou https://)",
    "O texto principal da página é baixado e vira um material.",
    "Adicionar",
)

private suspend fun submit(action: Action, model: BibliotecaModel, text: String): String? = when (action) {
    is Action.Rename -> model.rename(action.material.id, text)
    is Action.Subject -> model.setSubject(action.material.id, text)
    is Action.Delete -> model.delete(action.material.id)
    Action.AddPage -> model.addPage(text)
}

@Composable
private fun MaterialDialog(action: Action, model: BibliotecaModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val spec = specOf(action)
    var text by remember(action) { mutableStateOf(spec.initial) }
    var problem: String? by remember(action) { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(spec.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (spec.note.isNotEmpty()) Text(spec.note)
                spec.label?.let {
                    OutlinedTextField(
                        text,
                        { text = it },
                        Modifier.fillMaxWidth().testTag("material-text"),
                        label = { Text(it) },
                        singleLine = true,
                    )
                }
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("material-error"))
                }
            }
        },
        confirmButton = {
            Button(
                {
                    scope.launch {
                        problem = submit(action, model, text)
                        if (problem == null) onClose()
                    }
                },
                Modifier.testTag("material-confirm"),
            ) { Text(spec.confirm) }
        },
        dismissButton = { TextButton(onClose) { Text("Cancelar") } },
    )
}

/** How much room the pictures of the items take, and a way to remove the ones nothing points to. */
@Composable
private fun ImagesCard(model: BibliotecaModel, scope: CoroutineScope) {
    LaunchedEffect(model) { model.loadImageStats() }
    val stats = model.imageStats ?: return
    Card(Modifier.fillMaxWidth().testTag("images-card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Imagens dos itens", style = MaterialTheme.typography.titleMedium)
            Text(
                "${stats.count} imagens (${megabytes(stats.bytes)}) · ${stats.unusedCount} sem uso " +
                    "(${megabytes(stats.unusedBytes)})",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("images-stats"),
            )
            model.sweepNotice?.let { Text(it, modifier = Modifier.testTag("images-notice")) }
            OutlinedButton(
                { scope.launch { model.sweepImages() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("images-sweep"),
                enabled = stats.unusedCount > 0,
            ) { Text("Remover imagens sem uso") }
        }
    }
}
