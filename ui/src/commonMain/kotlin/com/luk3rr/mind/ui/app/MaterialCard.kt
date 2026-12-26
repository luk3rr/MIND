/*
 * Filename: MaterialCard.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val COVER_RATIO = 0.7f
private const val PERCENT = 100
private val STATUS_HEIGHT = 22.dp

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
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MaterialCard(material: MaterialView, handlers: MaterialHandlers, modifier: Modifier = Modifier) {
    val model = handlers.model
    val menu = remember { mutableStateOf(false) }
    val main = mainAction(material, handlers)
    val actions = actionsOf(material, handlers)
    Card(modifier.testTag("material-${material.id}")) {
        Column(
            Modifier
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                event.changes.forEach { it.consume() }
                                menu.value = true
                            }
                        }
                    }
                }
                .combinedClickable(
                    role = Role.Button,
                    onLongClick = { menu.value = true },
                    onClick = { if (model.selecting) model.toggleSelected(material.id) else main() },
                )
                .padding(Space.m).testTag("open-material-${material.id}"),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Box {
                Cover(material, model)
                if (model.selecting) {
                    Checkbox(
                        material.id in model.selected,
                        { model.toggleSelected(material.id) },
                        Modifier.align(Alignment.TopStart).testTag("select-${material.id}"),
                    )
                }
            }
            Text(
                material.title,
                style = MaterialTheme.typography.titleSmall,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                kindLabel(material.kind),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(Modifier.heightIn(min = STATUS_HEIGHT)) { CardState(material, model) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s), horizontalArrangement = Arrangement.End) {
            ActionMenu(actions, "more-material-${material.id}", expanded = menu)
        }
    }
}

/** The first page of a PDF, or a plain block with the first letter of the title. */
@Composable
private fun Cover(material: MaterialView, model: BibliotecaModel) {
    val here = material.id !in model.missing
    val picture: ImageBitmap? by produceState(model.drawnCover(material.id), material.id, material.status, here) {
        value = model.cover(material)
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(Corners.panel))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val shown = picture
        if (shown != null) {
            Image(
                shown,
                contentDescription = "Capa de ${material.title}",
                modifier = Modifier.fillMaxWidth().testTag("material-cover-${material.id}"),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
        } else {
            Text(
                material.title.firstOrNull()?.uppercase().orEmpty(),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One line, never wrapped: the import, the analysis or the file that is not here. */
@Composable
private fun CardState(material: MaterialView, model: BibliotecaModel) {
    val palette = LocalPalette.current
    val tag = Modifier.testTag("state-${material.id}")
    val progress = material.analysis.progress?.let { " ${(it * PERCENT).roundToInt()}%" }.orEmpty()
    when {
        material.status == "failed" -> Pill("Falhou", palette.danger, tag)
        material.status != "indexed" -> Pill(statusLabel(material), palette.info, tag)
        material.id in model.missing -> Pill("Sem o arquivo aqui", palette.warning, tag)
        material.analysis.state == AnalysisState.ANALYZING -> Pill("Analisando$progress", palette.info, tag)
        material.analysis.state == AnalysisState.FAILED -> Pill("Análise falhou", palette.danger, tag)
        material.analysis.state == AnalysisState.PAUSED -> Pill("Análise pausada", palette.warning, tag)
    }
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
        Triple(LocalPdfReader.current, "read", "Ler"),
        Triple(LocalPdfWindow.current, "read-window", "Ler em nova janela"),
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
        MenuAction("Detalhes", "details-$id") { handlers.details(id) },
        MenuAction("Ver trechos", "chunks-$id", material.chunkCount > 0) {
            scope.launch { model.openChunks(material) }
        },
        MenuAction("Abrir original", "original-$id") { scope.launch { model.openOriginal(id) } }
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

/** How asking for the analysis is called, for a material that has none or whose analysis did not end. */
internal fun analyzeText(material: MaterialView): String? = when (material.analysis.state) {
    AnalysisState.NONE -> "Analisar"
    AnalysisState.FAILED, AnalysisState.PAUSED -> "Analisar de novo"
    AnalysisState.ANALYZING, AnalysisState.DONE -> null
}?.takeIf { material.status == "indexed" }
