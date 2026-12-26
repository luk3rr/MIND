/*
 * Filename: OriginalsView.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.FileState
import com.luk3rr.mind.core.sync.FilesStatus
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.core.sync.originalKey
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.Pill
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import kotlinx.coroutines.flow.StateFlow

/** How many files of the queue the panel names before "… e mais". */
private const val NEXT_SHOWN = 3
private const val PERCENT = 100

/** The originals of the materials of one workspace that come from the paired devices. */
class LibraryOriginals(private val api: SyncApi, private val workspaceId: Int) {
    val files: StateFlow<FilesStatus> get() = api.files

    /** Where the original of the material [materialId] is in the queue; `null` when it is not in it. */
    fun stateOf(files: FilesStatus, materialId: Int): FileState? =
        originalKey(workspaceId, materialId).let { key -> files.files.firstOrNull { it.key == key } }

    /** The person wants it here: first in the queue, even above the limit, and again when it failed. */
    suspend fun fetch(materialId: Int) = api.fetchOriginal(workspaceId, materialId)
}

/** "18 de 32 MB". */
private fun progressText(state: FileState) = "${megabytes(state.done)} de ${megabytes(state.size)}"

/** What the cell of the original says for a file of the queue. */
internal fun originalLabel(state: FileState?): String = when (state?.stage) {
    null -> "Não está aqui"
    FileStage.FETCHING -> "Baixando · ${if (state.size > 0) state.done * PERCENT / state.size else 0}%"
    FileStage.QUEUED -> "Na fila · ${megabytes(state.size)}"
    FileStage.TOO_LARGE -> "Acima de 200 MB · ${megabytes(state.size)}"
    FileStage.NO_SPACE -> "Sem espaço · ${megabytes(state.size)}"
    FileStage.WAITING -> "Esperando aparelho"
    FileStage.FAILED -> "Falhou"
}

/** The state of the original of a material: here, arriving, waiting, or why it did not come, with what can be done. */
@Composable
internal fun OriginalCell(material: Int, here: Boolean, state: FileState?, fetch: () -> Unit) {
    val palette = LocalPalette.current
    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        when {
            here -> Pill("✓ Aqui", palette.success, Modifier.testTag("original-here-$material"))

            else -> {
                val color = when (state?.stage) {
                    FileStage.FAILED -> palette.danger
                    FileStage.NO_SPACE, FileStage.TOO_LARGE, FileStage.WAITING -> palette.warning
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> palette.info
                }
                Pill(originalLabel(state), color, Modifier.testTag("original-state-$material"))
                state?.reason?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when (state?.stage) {
                    FileStage.TOO_LARGE, FileStage.NO_SPACE ->
                        TextButton(fetch, Modifier.testTag("original-fetch-$material")) {
                            Text("Baixar neste aparelho")
                        }

                    FileStage.WAITING, FileStage.FAILED ->
                        TextButton(fetch, Modifier.testTag("original-retry-$material")) { Text("Tentar de novo") }

                    else -> Unit
                }
            }
        }
    }
}

/** What the notice of a material whose original has not arrived says about where its file is. */
private fun arrivingText(state: FileState?): String = when (state?.stage) {
    FileStage.FETCHING ->
        "O PDF está chegando de ${state.from ?: "outro aparelho"}: ${progressText(state)}. Ele abre quando terminar."

    FileStage.QUEUED -> "O PDF está na fila e passou à frente dos outros: chega logo que o atual terminar."

    FileStage.TOO_LARGE ->
        "O PDF tem ${megabytes(state.size)}, acima do limite de 200 MB para baixar sozinho. " +
            "Baixe-o neste aparelho para ler."

    FileStage.NO_SPACE -> "Baixar o PDF deixaria menos de 1 GB livre neste aparelho."

    FileStage.WAITING, FileStage.FAILED ->
        (state.reason ?: "O PDF não chegou.") + " Tente de novo com um aparelho que o tenha ligado e por perto."

    null ->
        "O PDF ainda não está neste aparelho. Ele vem de um aparelho pareado que o tenha, " +
            "quando a sincronização estiver ligada."
}

/** What the person can do from the notice, when there is something to do. */
private fun arrivingAction(state: FileState?): String? = when (state?.stage) {
    FileStage.TOO_LARGE, FileStage.NO_SPACE -> "Baixar neste aparelho"
    FileStage.WAITING, FileStage.FAILED -> "Tentar de novo"
    else -> null
}

/** Told when the person opens a material whose original has not arrived: what it waits for, and that it goes first. */
@Composable
internal fun ArrivingDialog(title: String, state: FileState?, fetch: () -> Unit, onDismiss: () -> Unit) {
    val text = arrivingText(state)
    val action = arrivingAction(state)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("O PDF ainda está chegando") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(text, Modifier.testTag("arriving-text"))
                if (state?.stage == FileStage.FETCHING && state.size > 0) {
                    LinearProgressIndicator({ state.done.toFloat() / state.size }, Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (action != null) {
                Button(
                    {
                        fetch()
                        onDismiss()
                    },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("arriving-fetch"),
                ) { Text(action) }
            } else {
                Button(onDismiss, Modifier.heightIn(min = TOUCH_TARGET).testTag("arriving-ok")) { Text("Entendi") }
            }
        },
        dismissButton = if (action != null) {
            { TextButton(onDismiss) { Text("Fechar") } }
        } else {
            null
        },
    )
}

/** The originals that are arriving from the paired devices, in the screen of the devices. */
@Composable
internal fun FilesPanel(files: FilesStatus, live: LiveState) {
    val palette = LocalPalette.current
    val queue = files.files
    val waiting = queue.filter { it.stage == FileStage.QUEUED || it.stage == FileStage.FETCHING }
    val large = queue.count { it.stage == FileStage.TOO_LARGE }
    val noSpace = queue.count { it.stage == FileStage.NO_SPACE }
    val noDevice = queue.count { it.stage == FileStage.WAITING || it.stage == FileStage.FAILED }
    Card(Modifier.fillMaxWidth().testTag("files-panel")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Arquivos", style = MaterialTheme.typography.titleMedium)
            val total = megabytes(waiting.sumOf { it.size })
            when {
                queue.isEmpty() -> {
                    Pill("✓ Em dia", palette.success, Modifier.testTag("files-state"))
                    Text("Nada a baixar: o que cabe e foi pedido está neste aparelho.")
                }

                live == LiveState.PAUSED && waiting.isNotEmpty() -> {
                    Pill("❚❚ Pausado", palette.warning, Modifier.testTag("files-state"))
                    Text(
                        "${waiting.size} na fila ($total). O arquivo pela metade continua de onde parou ao retomar.",
                    )
                }

                files.current != null -> {
                    Pill("↓ Baixando", palette.info, Modifier.testTag("files-state"))
                    Text("${waiting.size} na fila · $total")
                    Current(checkNotNull(files.current))
                }

                waiting.isNotEmpty() -> {
                    Pill("↓ Na fila", palette.info, Modifier.testTag("files-state"))
                    Text("${waiting.size} na fila · $total")
                }

                else -> Pill("! Parado", palette.warning, Modifier.testTag("files-state"))
            }
            val next = waiting.filter { it.stage == FileStage.QUEUED }
            next.take(NEXT_SHOWN).forEach { file ->
                Text(
                    "${file.label} (${file.place}) · ${megabytes(file.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (next.size > NEXT_SHOWN) {
                Text("… e mais ${next.size - NEXT_SHOWN}", style = MaterialTheme.typography.bodySmall)
            }
            Notes(noSpace, large, noDevice)
        }
    }
}

@Composable
private fun Current(file: FileState) {
    Text(
        "Agora: ${file.label} (${file.place}), ${progressText(file)}" + (file.from?.let { ", de $it" } ?: ""),
        Modifier.testTag("files-current"),
    )
    if (file.size > 0) LinearProgressIndicator({ file.done.toFloat() / file.size }, Modifier.fillMaxWidth())
}

/** Why some files did not come. */
@Composable
private fun Notes(noSpace: Int, large: Int, noDevice: Int) {
    val notes = listOfNotNull(
        (
            "Baixar deixaria menos de 1 GB livre: " +
                countText(noSpace, "arquivo espera", "arquivos esperam") +
                " espaço; o app tenta de novo na próxima troca."
            )
            .takeIf { noSpace > 0 },
        (
            countText(
                large,
                "material acima de 200 MB não foi baixado",
                "materiais acima de 200 MB não foram baixados",
            ) +
                "; use \"Baixar neste aparelho\" na Biblioteca."
            )
            .takeIf { large > 0 },
        (
            countText(noDevice, "arquivo espera um aparelho que o tenha", "arquivos esperam um aparelho que os tenha") +
                "; a próxima troca tenta de novo."
            ).takeIf { noDevice > 0 },
    )
    notes.forEach {
        Text(
            it,
            Modifier.testTag("files-note"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
