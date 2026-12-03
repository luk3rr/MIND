/*
 * Filename: PictureAdjustDialog.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val PREVIEW_HEIGHT = 240.dp

/**
 * Cuts the edges and turns a picture by 90 degrees. It always starts from the original file, so the original is never
 * lost; the result is stored as a new picture that remembers it.
 */
internal class PictureAdjustment(private val loader: PictureLoader, private val picture: ImageRef) {
    private val originalHash = picture.source ?: picture.hash
    var original: LoadedPicture? by mutableStateOf(null)
        private set
    var adjust by mutableStateOf(Adjust())
    var problem: String? by mutableStateOf(null)
        private set
    var saving by mutableStateOf(false)
        private set

    suspend fun load() {
        original = loader.original(originalHash)
        if (original == null) problem = "Imagem indisponível: o arquivo não foi encontrado."
    }

    /** The reference to keep in the field, the original again when nothing changed; `null` when it failed. */
    suspend fun result(): ImageRef? {
        if (adjust == Adjust()) return ImageRef(originalHash, alt = picture.alt)
        val start = original ?: return null
        saving = true
        // The person asked for this picture, so a large result needs no second question.
        val stored = loader.attach(encodePng(adjusted(start.bitmap, adjust)), confirmLarge = true)
        saving = false
        problem = (stored as? Attached.Failed)?.message
        return (stored as? Attached.Stored)?.let { ImageRef(it.hash, originalHash, picture.alt) }
    }
}

@Composable
internal fun PictureAdjustDialog(model: PictureAdjustment, onUse: (ImageRef) -> Unit, onCancel: () -> Unit) {
    LaunchedEffect(model) { model.load() }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Ajustar imagem") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                model.original?.let { Controls(model, it) }
                model.problem?.let {
                    Text(it, Modifier.testTag("adjust-problem"), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                { scope.launch { model.result()?.let(onUse) } },
                Modifier.testTag("adjust-use"),
                enabled = model.original != null && !model.saving,
            ) { Text("Usar imagem") }
        },
        dismissButton = { TextButton(onCancel, Modifier.testTag("adjust-cancel")) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Controls(model: PictureAdjustment, original: LoadedPicture) {
    // The preview is the result itself, drawn again at each change.
    val shown = remember(original, model.adjust) { adjusted(original.bitmap, model.adjust) }
    Image(
        shown,
        "Prévia da imagem ajustada",
        Modifier.fillMaxWidth().heightIn(max = PREVIEW_HEIGHT).testTag("adjust-preview"),
        contentScale = ContentScale.Fit,
    )
    if (original.animated) Text("Só o primeiro quadro de um GIF animado é usado ao cortar ou girar.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Turn("↺ Girar à esquerda", "adjust-left") { model.adjust = model.adjust.turned(clockwise = false) }
        Turn("↻ Girar à direita", "adjust-right") { model.adjust = model.adjust.turned(clockwise = true) }
        Turn("Restaurar", "adjust-reset") { model.adjust = Adjust() }
    }
    Edge.entries.forEach { edge ->
        Text("${edge.label} (${model.adjust.of(edge)}%)", Modifier.testTag("adjust-label-${edge.name}"))
        Slider(
            model.adjust.of(edge).toFloat(),
            { model.adjust = model.adjust.cut(edge, it.roundToInt()) },
            Modifier.testTag("adjust-cut-${edge.name}"),
            valueRange = 0f..MAX_CUT.toFloat(),
        )
    }
    Text(
        "O arquivo original é guardado; o ajuste vale só para este item.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Turn(label: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(label) }
}
