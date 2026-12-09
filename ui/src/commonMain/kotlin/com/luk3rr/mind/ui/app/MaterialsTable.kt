/*
 * Filename: MaterialsTable.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.textColumn
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private const val DATE_CHARS = 10
private val TITLE_WIDTH = 190.dp
private val KIND_WIDTH = 72.dp
private val COUNT_WIDTH = 64.dp
private val STATUS_WIDTH = 92.dp
private val DATE_WIDTH = 84.dp
private val ACTIONS_WIDTH = 200.dp
private val CHECK_WIDTH = 44.dp
private val FOLDER_WIDTH = 110.dp
private val TAGS_WIDTH = 130.dp
private val ORIGINAL_WIDTH = 150.dp

/** What the rows of the table of materials need to act on them. */
internal class MaterialHandlers(
    val model: BibliotecaModel,
    val canWrite: Boolean,
    val pretests: LibraryPretests,
    val ask: (MaterialAction) -> Unit,
    val askFolder: (FolderAction) -> Unit = {},
)

/** The materials, one in each row, each with what can be done with it. */
@Composable
internal fun MaterialsTable(materials: List<MaterialView>, handlers: MaterialHandlers) {
    val folders = handlers.model.narrowing.folders.associate { it.id to it.name }
    val originals = handlers.model.originals
    val files = originals?.files?.collectAsState()?.value
    val original = if (originals != null && files != null) {
        TableColumn<MaterialView>("Original", ORIGINAL_WIDTH, primary = true) { material ->
            val scope = rememberCoroutineScope()
            OriginalCell(material.id, material.id !in handlers.model.missing, originals.stateOf(files, material.id)) {
                scope.launch { handlers.model.fetchOriginal(material.id) }
            }
        }
    } else {
        null
    }
    val columns = listOfNotNull(
        TableColumn<MaterialView>("", CHECK_WIDTH, primary = true) { Mark(it, handlers) },
        TableColumn("Material", TITLE_WIDTH, grow = 1.2f, primary = true) { Title(it, handlers) },
        textColumn("Pasta", FOLDER_WIDTH) { folders[it.folderId] ?: MaterialFilterState.NO_FOLDER },
        TableColumn("Tags", TAGS_WIDTH) { Tags(it) },
        textColumn("Trechos", COUNT_WIDTH, numeric = true) { it.chunkCount.toString() },
        TableColumn("Situação", STATUS_WIDTH, primary = true) { Status(it) },
        original,
        textColumn("Tipo", KIND_WIDTH) { kindLabel(it.kind) },
        textColumn("Importado", DATE_WIDTH) { it.createdAt.take(DATE_CHARS) },
        TableColumn("", ACTIONS_WIDTH, grow = 1f, primary = true) { Actions(it, handlers) },
    )
    Card(Modifier.fillMaxWidth()) {
        DataTable(
            columns,
            materials,
            { it.id },
            Modifier.padding(vertical = Space.xs),
            rowTag = { "material-${it.id}" },
        )
    }
}

/** The box that marks a material to be moved or tagged along with others; read-only devices have none. */
@Composable
private fun Mark(material: MaterialView, handlers: MaterialHandlers) {
    if (!handlers.canWrite) return
    Checkbox(
        material.id in handlers.model.selected,
        { handlers.model.toggleSelected(material.id) },
        Modifier.testTag("select-${material.id}"),
    )
}

/** "#prova #lista", or a dash when the material has no tag. */
@Composable
private fun Tags(material: MaterialView) {
    Text(
        if (material.tags.isEmpty()) "–" else material.tags.joinToString(" ") { "#$it" },
        Modifier.testTag("tags-${material.id}"),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Title(material: MaterialView, handlers: MaterialHandlers) {
    Column(Modifier.padding(vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(material.title, style = MaterialTheme.typography.titleSmall)
        Text(
            "Disciplina: ${material.subject.value} · ${analysisLabel(material)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (material.status == "failed") {
            Text(
                statusLabel(material),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        PretestOffer(material, handlers.canWrite, handlers.pretests)
    }
}

@Composable
private fun Status(material: MaterialView) {
    val palette = LocalPalette.current
    when (material.status) {
        "indexed" -> Pill(statusLabel(material), palette.success)
        "failed" -> Pill("Falhou", palette.danger)
        else -> Pill(statusLabel(material), palette.info)
    }
}

/** Reading comes first, in sight; what is done now and then is in the menu. */
@Composable
private fun Actions(material: MaterialView, handlers: MaterialHandlers) {
    val scope = rememberCoroutineScope()
    val model = handlers.model
    val write = handlers.canWrite
    val readers = readersOf(material).map { reader ->
        // Without the original here, reading says why and puts it first in the queue.
        if (material.id in model.missing && model.originals != null) {
            MenuAction(reader.label, reader.tag) { scope.launch { model.openArriving(material) } }
        } else {
            reader
        }
    }
    val chunks = MenuAction("Ver trechos", "chunks-${material.id}", material.chunkCount > 0) {
        scope.launch { model.openChunks(material) }
    }
    val more = listOfNotNull(
        chunks.takeIf { readers.isNotEmpty() },
        MenuAction("Abrir original", "original-${material.id}") { scope.launch { model.openOriginal(material.id) } }
            .takeIf { model.opensOriginals },
        analyzeText(material)?.let { label ->
            MenuAction(label, "analyze-${material.id}", write) { scope.launch { model.analyze(material.id) } }
        },
        MenuAction("Mover para…", "move-${material.id}", write) {
            handlers.askFolder(FolderAction.Move(listOf(material.id)))
        },
        MenuAction("Tags…", "tags-menu-${material.id}", write) {
            handlers.askFolder(FolderAction.Tags(listOf(material.id)))
        },
        MenuAction("Renomear", "rename-${material.id}", write) { handlers.ask(MaterialAction.Rename(material)) },
        MenuAction("Disciplina", "subject-${material.id}", write) { handlers.ask(MaterialAction.Subject(material)) },
        MenuAction("Apagar", "delete-material-${material.id}", write, destructive = true) {
            handlers.ask(MaterialAction.Delete(material))
        },
    )
    FlowRow {
        readers.forEach { Action(it.label, it.tag, true, it.run) }
        if (readers.isEmpty()) Action(chunks.label, chunks.tag, chunks.enabled, chunks.run)
        ActionMenu(more, "more-material-${material.id}")
    }
}

/** The ways of reading the PDF inside the app that this device has. */
@Composable
private fun readersOf(material: MaterialView): List<MenuAction> {
    if (material.kind != "pdf") return emptyList()
    return listOf(
        Triple(LocalPdfReader.current, "read", "Ler"),
        Triple(LocalPdfWindow.current, "read-window", "Ler em nova janela"),
    ).mapNotNull { (reader, tag, label) ->
        reader?.let { open -> MenuAction(label, "$tag-${material.id}") { open(ReaderTarget(material.id)) } }
    }
}

/** How asking for the analysis is called, for a material that has none or whose analysis did not end. */
private fun analyzeText(material: MaterialView): String? = when (material.analysis.state) {
    AnalysisState.NONE -> "Analisar"
    AnalysisState.FAILED, AnalysisState.PAUSED -> "Analisar de novo"
    AnalysisState.ANALYZING, AnalysisState.DONE -> null
}?.takeIf { material.status == "indexed" }

@Composable
private fun Action(label: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick, Modifier.testTag(tag), enabled) { Text(label) }
}
