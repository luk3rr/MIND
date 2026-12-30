/*
 * Filename: MaterialCard.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.clickable
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.theme.LocalPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val PERCENT = 100

/** What the cards of the materials need to act on them. */
internal class MaterialHandlers(
    val model: BibliotecaModel,
    val canWrite: Boolean,
    val pretests: LibraryPretests,
    val ask: (MaterialAction) -> Unit,
    val tags: (List<Int>) -> Unit,
    val details: (Int) -> Unit,
)

/**
 * A material as its cover, title, kind and, only while there is something to say, its state. A click reads it; the
 * "Mais" button, the right button of the mouse and a long touch open its actions. While materials are being selected,
 * a click marks it.
 */
@Composable
internal fun MaterialCard(material: MaterialView, handlers: MaterialHandlers, modifier: Modifier = Modifier) {
    val model = handlers.model
    val main = mainAction(material, handlers)
    val here = material.id !in model.missing
    val picture: ImageBitmap? by produceState(model.drawnCover(material.id), material.id, material.status, here) {
        value = model.cover(material)
    }
    val problem = problemOf(material, model)
    val pill = problem ?: (FINISHED_LABEL to LocalPalette.current.success).takeIf { material.read }
    CoverCard(
        CoverFace(material.title, picture, "material-cover-${material.id}"),
        actionsOf(material, handlers),
        "more-material-${material.id}",
        modifier.testTag("material-${material.id}"),
        Modifier
            .clickable(role = Role.Button) { if (model.selecting) model.toggleSelected(material.id) else main() }
            .testTag("open-material-${material.id}"),
        subtitle = { CoverSubtitle(kindLabel(material.kind)) },
        state = { CardState(material, pill) },
        overlay = {
            if (model.selecting) {
                Checkbox(
                    material.id in model.selected,
                    { model.toggleSelected(material.id) },
                    Modifier.align(Alignment.TopStart).testTag("select-${material.id}"),
                )
            }
        },
    ) {
        val progress = materialProgressLabel(material)
            ?.let { cardProgressLabel(material.lastPage, material.pageCount, material.read, problem != null) }
        // The line is kept without a text, so the cards of a row stay the same height.
        CoverProgress(
            progress.orEmpty(),
            if (progress == null) Modifier else Modifier.testTag("material-progress-${material.id}"),
        )
    }
}

/** What is wrong or under way with a material, and its color: the import, the analysis or the file that is not here. */
@Composable
private fun problemOf(material: MaterialView, model: BibliotecaModel): Pair<String, Color>? {
    val palette = LocalPalette.current
    val progress = material.analysis.progress?.let { " ${(it * PERCENT).roundToInt()}%" }.orEmpty()
    return when {
        material.status == "failed" -> "Falhou" to palette.danger
        material.status != "indexed" -> statusLabel(material) to palette.info
        material.id in model.missing -> "Sem o arquivo aqui" to palette.warning
        material.analysis.state == AnalysisState.ANALYZING -> "Analisando$progress" to palette.info
        material.analysis.state == AnalysisState.FAILED -> "Análise falhou" to palette.danger
        material.analysis.state == AnalysisState.PAUSED -> "Análise pausada" to palette.warning
        else -> null
    }
}

/** One line, never wrapped. */
@Composable
private fun CardState(material: MaterialView, pill: Pair<String, Color>?) {
    pill?.let { (text, color) -> Pill(text, color, Modifier.testTag("state-${material.id}")) }
}

/** What a click on the cover does: read the PDF, else show the chunks, else the details. */
@Composable
private fun mainAction(material: MaterialView, handlers: MaterialHandlers): () -> Unit {
    val scope = rememberCoroutineScope()
    val reader = readersOf(material, handlers).firstOrNull()
    return reader?.run ?: {
        if (material.chunkCount > 0) {
            scope.launch { handlers.model.openChunks(material) }
        } else {
            handlers.details(material.id)
        }
    }
}

/** The ways of reading the PDF inside the app that this device has; without the file here, they say why. */
@Composable
internal fun readersOf(material: MaterialView, handlers: MaterialHandlers): List<MenuAction> {
    if (material.kind != "pdf") return emptyList()
    val scope = rememberCoroutineScope()
    val model = handlers.model
    return listOf(
        Triple(LocalPdfReader.current, "read", "Abrir"),
        Triple(LocalPdfWindow.current, "read-window", "Abrir em nova janela"),
    ).mapNotNull { (reader, tag, label) ->
        reader?.let { open ->
            MenuAction(label, "$tag-${material.id}") {
                if (material.id in model.missing && model.originals != null) {
                    scope.launch { model.openArriving(material) }
                } else {
                    open(ReaderTarget(material.id))
                }
            }
        }
    }
}

@Composable
private fun actionsOf(material: MaterialView, handlers: MaterialHandlers): List<MenuAction> {
    val scope = rememberCoroutineScope()
    val model = handlers.model
    val write = handlers.canWrite
    val id = material.id
    return readersOf(material, handlers) + listOfNotNull(
        MenuAction(readMarkLabel(material.read), "mark-read-$id", write) {
            scope.launch { model.setRead(id, !material.read) }
        }.takeIf { material.kind == "pdf" },
        MenuAction("Detalhes", "details-$id") { handlers.details(id) },
        MenuAction("Ver trechos", "chunks-$id", material.chunkCount > 0) {
            scope.launch { model.openChunks(material) }
        },
        MenuAction("Abrir no sistema", "original-$id") { scope.launch { model.openOriginal(id) } }
            .takeIf { model.opensOriginals },
        analyzeText(material)?.let { label ->
            MenuAction(label, "analyze-$id", write) { scope.launch { model.analyze(id) } }
        },
        MenuAction("Tags…", "tags-menu-$id", write) { handlers.tags(listOf(id)) },
        MenuAction("Renomear", "rename-$id", write) { handlers.ask(MaterialAction.Rename(material)) },
        MenuAction("Disciplina", "subject-$id", write) { handlers.ask(MaterialAction.Subject(material)) },
        MenuAction("Apagar", "delete-material-$id", write, destructive = true) {
            handlers.ask(MaterialAction.Delete(material))
        },
    )
}

/** What the action that marks or unmarks a PDF is called. */
internal fun readMarkLabel(read: Boolean): String = if (read) "Marcar como não lido" else "Marcar como lido"

/** How asking for the analysis is called, for a material that has none or whose analysis did not end. */
internal fun analyzeText(material: MaterialView): String? = when (material.analysis.state) {
    AnalysisState.NONE -> "Analisar"
    AnalysisState.FAILED, AnalysisState.PAUSED -> "Analisar de novo"
    AnalysisState.ANALYZING, AnalysisState.DONE -> null
}?.takeIf { material.status == "indexed" }
