/*
 * Filename: MaterialDetails.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val DATE_CHARS = 10

/** Everything about one material, with what is done about each part beside it. */
@Composable
internal fun MaterialDetails(material: MaterialView, handlers: MaterialHandlers, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val model = handlers.model
    val write = handlers.canWrite
    val id = material.id
    val reader = readersOf(material, handlers).firstOrNull()
    DetailsDialog(
        material.title,
        "material-details",
        "details-close",
        "details-read",
        reader?.run,
        onClose,
    ) {
        Fact("Tipo") { Text(kindLabel(material.kind)) }
        Fact("Situação") { Text(statusLabel(material)) }
        AboutFacts(material, handlers)
        Fact("Trechos") {
            Text(material.chunkCount.toString())
            if (material.chunkCount > 0) {
                TextButton({
                    onClose()
                    scope.launch { model.openChunks(material) }
                }, Modifier.testTag("details-chunks")) { Text("Ver trechos") }
            }
        }
        if (material.kind == "pdf") {
            material.pageCount?.let { Fact("Páginas") { Text(it.toString()) } }
        }
        materialProgressLabel(material)?.let { Fact("Progresso") { Text(it) } }
        Fact("Importado") { Text(material.createdAt.take(DATE_CHARS)) }
        OriginalFact(material, handlers)
        PretestOffer(material, write, handlers.pretests)
    }
}

/** The subject, the analysis and the tags, each with the way to change it. */
@Composable
private fun AboutFacts(material: MaterialView, handlers: MaterialHandlers) {
    val scope = rememberCoroutineScope()
    val model = handlers.model
    val write = handlers.canWrite
    val id = material.id
    Fact("Disciplina") {
        Text(material.subject.value)
        if (write) {
            TextButton(
                { handlers.ask(MaterialAction.Subject(material)) },
                Modifier.testTag("details-subject"),
            ) { Text("Alterar") }
        }
    }
    Fact("Análise") {
        Text(analysisLabel(material))
        analyzeText(material)?.takeIf { write }?.let { label ->
            TextButton({ scope.launch { model.analyze(id) } }, Modifier.testTag("details-analyze")) {
                Text(label)
            }
        }
    }
    Fact("Tags") {
        Text(
            if (material.tags.isEmpty()) "Nenhuma" else material.tags.joinToString(" ") { "#$it" },
            Modifier.testTag("tags-$id"),
        )
        if (write) {
            TextButton({ handlers.tags(listOf(id)) }, Modifier.testTag("details-tags")) {
                Text("Tags…")
            }
        }
    }
}

/** Whether the file is on this device, the way to fetch it and the way to open it outside the app. */
@Composable
private fun OriginalFact(material: MaterialView, handlers: MaterialHandlers) {
    val scope = rememberCoroutineScope()
    val model = handlers.model
    val originals = model.originals
    val files = originals?.files?.collectAsState()?.value
    Fact("Original") {
        if (originals != null && files != null) {
            OriginalCell(material.id, material.id !in model.missing, originals.stateOf(files, material.id)) {
                scope.launch { model.fetchOriginal(material.id) }
            }
        }
        if (model.opensOriginals) {
            TextButton({ scope.launch { model.openOriginal(material.id) } }, Modifier.testTag("details-original")) {
                Text("Abrir no sistema")
            }
        }
    }
}
