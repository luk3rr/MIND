/*
 * Filename: PictureEditor.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private const val LARGE_NOTE = "O arquivo é grande (20 MB ou mais). Anexar mesmo assim?"

/** Chooses a picture file and gives its bytes (`null` if the person gave up); `null` itself when it cannot. */
val LocalImagePicker = staticCompositionLocalOf<(suspend () -> ByteArray?)?> { null }

/** A large file that waits for a yes, and the picture it takes the place of; `null` adds it at the end. */
private class Waiting(val bytes: ByteArray, val replaceAt: Int?)

/** What the person is doing to the pictures of one field. */
private class FieldPictures(
    private val loader: PictureLoader?,
    private val picker: (suspend () -> ByteArray?)?,
    private val scope: CoroutineScope,
    /** The latest list, so two pictures attached one after the other both stay. */
    private val current: () -> List<ImageRef>,
    val save: (List<ImageRef>) -> Unit,
) {
    var problem: String? by mutableStateOf(null)
        private set
    var large: Waiting? by mutableStateOf(null)
        private set

    /** The position of the picture being cut or turned. */
    var adjusting: Int? by mutableStateOf(null)

    /** Files are being dragged over the field. */
    var over by mutableStateOf(false)

    val canAttach: Boolean get() = loader != null && picker != null
    val canTake: Boolean get() = loader != null
    val canAdjust: Boolean get() = loader != null

    fun adjustment(index: Int): PictureAdjustment? =
        loader?.let { found -> current().getOrNull(index)?.let { PictureAdjustment(found, it) } }

    fun choose(replaceAt: Int? = null) {
        scope.launch {
            val bytes = picker?.invoke() ?: return@launch
            store(Waiting(bytes, replaceAt), confirmed = false)
        }
    }

    /** Attaches pasted or dropped pictures, in the order they came. */
    fun take(pictures: List<ByteArray>) {
        scope.launch {
            val found = loader ?: return@launch
            // Saved all at once: the list on the screen only follows after it is drawn again.
            val stored = mutableListOf<ImageRef>()
            var refused: String? = null
            pictures.forEach { bytes ->
                when (val result = found.attach(bytes, false)) {
                    is Attached.Stored -> stored += ImageRef(result.hash)
                    Attached.Large -> large = Waiting(bytes, null)
                    is Attached.Failed -> refused = result.message
                }
            }
            problem = refused
            if (stored.isNotEmpty()) save(current() + stored)
        }
    }

    fun confirmLarge() {
        val waiting = large ?: return
        large = null
        scope.launch { store(waiting, confirmed = true) }
    }

    fun giveUp() {
        large = null
    }

    private suspend fun store(waiting: Waiting, confirmed: Boolean) {
        when (val result = loader?.attach(waiting.bytes, confirmed) ?: return) {
            is Attached.Stored -> {
                problem = null
                save(placed(result.hash, waiting.replaceAt))
            }

            Attached.Large -> large = waiting

            is Attached.Failed -> problem = result.message
        }
    }

    // Replacing keeps the place and the description of the picture that was there.
    private fun placed(hash: String, replaceAt: Int?): List<ImageRef> {
        val list = current()
        if (replaceAt == null) return list + ImageRef(hash)
        return changed(list, replaceAt) { ImageRef(hash, alt = it.alt) }
    }
}

/**
 * The pictures of one field of an item, each with its description and ways to move, cut or turn, replace and take it
 * out, and a way to attach another. Pictures may also be dropped on the field, or pasted while writing in [text], the
 * text of the same field.
 */
@Composable
fun PictureEditor(
    images: JsonObject,
    field: String,
    label: String,
    text: @Composable () -> Unit = {},
    onChange: (JsonObject) -> Unit,
) {
    val picker = LocalImagePicker.current
    val loader = LocalPictures.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(images)
    val changedBy by rememberUpdatedState(onChange)
    val state = remember(field, loader, picker) {
        FieldPictures(loader, picker, scope, { picturesOf(latest, field) }) {
            changedBy(withPictures(latest, field, it))
        }
    }
    val refs = picturesOf(images, field)
    Column(Modifier.takesPictures(state, field), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        text()
        if (refs.isNotEmpty()) Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        refs.forEachIndexed { index, ref -> PictureRow(state, field, refs, index, ref) }
        if (state.canAttach) {
            Action("Anexar imagem ($label)", "picture-add-$field") { state.choose() }
        }
        if (state.large != null) {
            Text(LARGE_NOTE, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Buttons {
                Action("Anexar", "picture-large-yes-$field", onClick = state::confirmLarge)
                TextButton(state::giveUp) { Text("Cancelar") }
            }
        }
        state.problem?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("picture-error-$field"))
        }
    }
    state.adjusting?.let { index ->
        val adjustment = remember(index) { state.adjustment(index) } ?: return@let
        PictureAdjustDialog(
            adjustment,
            onUse = { used ->
                state.save(changed(picturesOf(latest, field), index) { used })
                state.adjusting = null
            },
            onCancel = { state.adjusting = null },
        )
    }
}

/** Dropping files on the field, and Ctrl+V with a picture on the clipboard, attach to it. */
@Composable
private fun Modifier.takesPictures(state: FieldPictures, field: String): Modifier {
    if (!state.canTake) return this
    val clipboard = LocalClipboardPictures.current
    val edge = if (state.over) MaterialTheme.colorScheme.primary else Color.Transparent
    return testTag("picture-field-$field")
        .border(1.dp, edge, RoundedCornerShape(8.dp))
        .droppedPictures({ state.over = it }, state::take)
        .onPreviewKeyEvent { event ->
            val paste = event.type == KeyEventType.KeyDown && event.key == Key.V &&
                (event.isCtrlPressed || event.isMetaPressed)
            val pictures = if (paste) clipboard() else emptyList()
            // With no picture on the clipboard the key goes on to the text, which pastes as usual.
            if (pictures.isNotEmpty()) state.take(pictures)
            pictures.isNotEmpty()
        }
}

@Composable
private fun PictureRow(state: FieldPictures, field: String, refs: List<ImageRef>, index: Int, ref: ImageRef) {
    val suffix = "$field-$index"
    Pictures(withPictures(JsonObject(emptyMap()), field, listOf(ref)), field)
    OutlinedTextField(
        ref.alt.orEmpty(),
        { typed -> state.save(changed(refs, index) { it.copy(alt = typed.take(MAX_ALT).ifEmpty { null }) }) },
        Modifier.fillMaxWidth().testTag("picture-alt-$suffix"),
        placeholder = { Text("Texto alternativo ou legenda (opcional)") },
        singleLine = true,
    )
    Buttons {
        if (refs.size > 1) {
            Action("↑", "picture-up-$suffix", index > 0) { state.save(moved(refs, index, index - 1)) }
            Action("↓", "picture-down-$suffix", index < refs.lastIndex) { state.save(moved(refs, index, index + 1)) }
        }
        if (state.canAdjust) Action("Editar", "picture-edit-$suffix") { state.adjusting = index }
        if (state.canAttach) Action("Substituir", "picture-replace-$suffix") { state.choose(index) }
        Action("Tirar", "picture-remove-$suffix") { state.save(refs.filterIndexed { at, _ -> at != index }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Action(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag), enabled = enabled) { Text(label) }
}
