/*
 * Filename: BibliotecaScreen.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small composable per part of the library

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
private const val REPEATED_SHOWN = 8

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
internal sealed interface MaterialAction {
    data class Rename(val material: MaterialView) : MaterialAction

    data class Subject(val material: MaterialView) : MaterialAction

    data class Delete(val material: MaterialView) : MaterialAction

    data object AddPage : MaterialAction
}

/** The library: the materials of the workspace, a search over their text and the way into their chunks. */
@Composable
fun BibliotecaScreen(model: BibliotecaModel, canWrite: Boolean, pretests: LibraryPretests = LibraryPretests()) {
    val revision = LocalDataRevision.current
    LaunchedEffect(model, revision) { if (!model.loaded || revision > 0) model.load() }
    model.originals?.let { originals ->
        // A file that leaves the queue has arrived (or is no longer wanted): which originals are here is read again.
        val keys = originals.files.collectAsState().value.files.map { it.key }.toSet()
        LaunchedEffect(model, keys) { model.loadMissing() }
    }
    model.arriving?.let { material ->
        val scope = rememberCoroutineScope()
        val originals = model.originals
        val files = originals?.files?.collectAsState()?.value
        ArrivingDialog(
            material.title,
            if (originals != null && files != null) originals.stateOf(files, material.id) else null,
            { scope.launch { model.fetchOriginal(material.id) } },
            model::closeArriving,
        )
    }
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

/** The materials as covers; files dropped over them are added. */
@Composable
private fun Materials(model: BibliotecaModel, canWrite: Boolean, pretests: LibraryPretests) {
    var dropping by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dropTarget = if (canWrite) {
        Modifier.droppedFileTree(model.extensions, { dropping = it }) { dropped ->
            scope.launch { model.addFiles(dropped.items, dropped.truncated) }
        }
    } else {
        Modifier
    }
    Box(Modifier.fillMaxSize().then(dropTarget)) {
        MaterialList(model, canWrite, pretests)
        if (dropping) DropHint()
    }
}

/** Tells, while files are held over the library, that they can be let go to be added. */
@Composable
private fun DropHint() {
    Box(
        Modifier.fillMaxSize().padding(8.dp)
            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
            .testTag("library-drop"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "Solte para adicionar",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

/** What the list says when no material shows: no material at all or a filter that finds none. */
@Composable
private fun EmptyList(model: BibliotecaModel) {
    val narrowing = model.narrowing
    val text = if (model.materials.isEmpty()) {
        "Nenhum material ainda. Adicione um arquivo ou uma página da web para começar a gerar cards."
    } else {
        "Nenhum material com todas as tags escolhidas."
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, Modifier.testTag("library-empty"))
            if (narrowing.filter.active) {
                TextButton(model::clearFilter, Modifier.testTag("empty-clear")) {
                    Text("Limpar filtro")
                }
            }
        }
    }
}

@Composable
private fun MaterialList(model: BibliotecaModel, canWrite: Boolean, pretests: LibraryPretests) {
    val scope = rememberCoroutineScope()
    var action: MaterialAction? by remember { mutableStateOf(null) }
    var tagging: List<Int>? by remember { mutableStateOf(null) }
    var detailed: Int? by remember { mutableStateOf(null) }
    val handlers = MaterialHandlers(model, canWrite, pretests, { action = it }, { tagging = it }) { detailed = it }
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
        AddFailures(model.addFailures)
        SearchBox(model, scope)
        AddButtons(model, canWrite, scope) { action = MaterialAction.AddPage }
        TagFilter(model.narrowing, model::toggleTag, model::clearFilter)
        FilterSummary(model.narrowing, model.visibleMaterials.size)
        if (model.selecting) MarkedMaterials(model) { tagging = it }
        if (model.loaded && model.visibleMaterials.isEmpty()) EmptyList(model)
        ListSearch(
            model.materialsPosition,
            model.visibleMaterials.size,
            "Filtrar materiais pelo nome",
            "materials-search",
        )
        ListActions(model, canWrite)
        val slice = model.materialsPosition.slice(model.visibleMaterials) { "${it.title} ${it.kind} ${it.filename}" }
        if (slice.items.isNotEmpty()) MaterialGrid(slice.items, handlers)
        Pager(model.materialsPosition, slice)
        if (canWrite) ImagesCard(model, scope)
    }
    model.materials.firstOrNull { it.id == detailed }?.let { MaterialDetails(it, handlers) { detailed = null } }
    action?.let { MaterialDialog(it, model) { action = null } }
    tagging?.let { TagsDialog(it, model) { tagging = null } }
    model.pendingAdd?.let { RepeatedDialog(it, model, scope) }
}

/** The ways of putting a material in the library. */
@Composable
private fun AddButtons(model: BibliotecaModel, canWrite: Boolean, scope: CoroutineScope, onPage: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AddFile(model, canWrite, scope)
        if (canWrite && model.readsWebPages) {
            OutlinedButton(onPage, Modifier.heightIn(min = TOUCH_TARGET).testTag("library-add-page")) {
                Text("Adicionar página da web")
            }
        }
    }
}

/** What is done with the materials marked in the list. */
@Composable
private fun MarkedMaterials(model: BibliotecaModel, onTags: (List<Int>) -> Unit) {
    SelectionBar(
        model.selected.size,
        { onTags(model.selected.toList()) },
        { model.selectAll(model.visibleMaterials.map { it.id }) },
        model::clearSelection,
    )
}

/** The order of the list and the way to start marking materials. */
@Composable
private fun ListActions(model: BibliotecaModel, canWrite: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (model.materials.size > 1) SortButton(model)
        if (canWrite && !model.selecting && model.materials.isNotEmpty()) {
            TextButton(model::startSelecting, Modifier.heightIn(min = TOUCH_TARGET).testTag("select-start")) {
                Text("Selecionar")
            }
        }
    }
}

/** The files the last addition could not take, each with its reason. */
@Composable
private fun AddFailures(failures: List<String>) {
    if (failures.isEmpty()) return
    val title =
        if (failures.size > 1) "${failures.size} arquivos não foram adicionados:" else "Um arquivo não foi adicionado:"
    val text = (listOf(title) + failures).joinToString("\n")
    Notice(text, MaterialTheme.colorScheme.error, Modifier.testTag("library-add-failures"))
}

@Composable
private fun AddFile(model: BibliotecaModel, canWrite: Boolean, scope: CoroutineScope) {
    val chooser = LocalMultiFileChooser.current
    if (!canWrite || chooser == null) return
    OutlinedButton(
        { scope.launch { model.addFiles(chooser(model.extensions)) } },
        Modifier.heightIn(min = TOUCH_TARGET).testTag("library-add"),
        enabled = !model.adding,
    ) { Text("Adicionar arquivos (${addable(model.extensions)})") }
}

/** Asks what to do with the files that are already in the library, before any of them is added. */
@Composable
private fun RepeatedDialog(pending: PendingAdd, model: BibliotecaModel, scope: CoroutineScope) {
    val many = pending.repeated.size > 1
    AlertDialog(
        onDismissRequest = { scope.launch { model.decide(RepeatedChoice.CANCEL) } },
        title = {
            val count = pending.repeated.size
            Text(if (many) "$count arquivos já estão na Biblioteca" else "Um arquivo já está na Biblioteca")
        },
        text = {
            Column(Modifier.testTag("repeated-dialog"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Importar de novo cria outro material com o mesmo nome.")
                pending.repeated.take(REPEATED_SHOWN).forEach { Text("• $it") }
                if (pending.repeated.size > REPEATED_SHOWN) Text("e mais ${pending.repeated.size - REPEATED_SHOWN}…")
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    { scope.launch { model.decide(RepeatedChoice.CANCEL) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("repeated-cancel"),
                ) { Text("Cancelar") }
                OutlinedButton(
                    { scope.launch { model.decide(RepeatedChoice.SKIP) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("repeated-skip"),
                ) { Text("Pular repetidos") }
                Button(
                    { scope.launch { model.decide(RepeatedChoice.ADD_ALL) } },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("repeated-add"),
                ) { Text("Importar mesmo assim") }
            }
        },
    )
}

@Composable
internal fun SearchBox(model: BibliotecaModel, scope: CoroutineScope) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            model.query,
            { model.query = it },
            Modifier.weight(1f).testTag("library-query"),
            placeholder = { Text("Buscar no texto dos materiais") },
            singleLine = true,
        )
        Button(
            { scope.launch { model.search() } },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("library-search"),
            enabled = model.query.isNotBlank(),
        ) { Text("Buscar") }
    }
}

/** What a dialog says and starts with, for each thing the person can do to a material. */
private class Spec(val title: String, val initial: String, val label: String?, val note: String, val confirm: String)

private fun specOf(action: MaterialAction): Spec = when (action) {
    MaterialAction.AddPage -> ADD_PAGE

    is MaterialAction.Rename -> Spec("Renomear material", action.material.title, "Nome", "", "Salvar")

    is MaterialAction.Subject ->
        Spec(
            "Disciplina do material",
            action.material.subject.informed.orEmpty(),
            "Disciplina",
            "Deixe vazio para voltar à disciplina que a análise encontrou " +
                "(${action.material.subject.inferred ?: "nenhuma"}).",
            "Salvar",
        )

    is MaterialAction.Delete ->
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

private suspend fun submit(action: MaterialAction, model: BibliotecaModel, text: String): String? = when (action) {
    is MaterialAction.Rename -> model.rename(action.material.id, text)
    is MaterialAction.Subject -> model.setSubject(action.material.id, text)
    is MaterialAction.Delete -> model.delete(action.material.id)
    MaterialAction.AddPage -> model.addPage(text)
}

@Composable
private fun MaterialDialog(action: MaterialAction, model: BibliotecaModel, onClose: () -> Unit) {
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
