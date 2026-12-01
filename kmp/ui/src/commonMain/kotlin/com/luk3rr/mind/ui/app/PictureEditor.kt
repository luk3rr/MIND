/*
 * Filename: PictureEditor.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val TOUCH_TARGET = 48.dp
private const val LARGE_NOTE = "O arquivo é grande (20 MB ou mais). Anexar mesmo assim?"

/** Chooses a picture file and gives its bytes (`null` if the person gave up); `null` itself when it cannot. */
val LocalImagePicker = staticCompositionLocalOf<(suspend () -> ByteArray?)?> { null }

/** [images] with [hash] added to the end of [field]. */
internal fun withPicture(images: JsonObject, field: String, hash: String): JsonObject {
    val current = (images[field] as? JsonArray).orEmpty()
    val ref = JsonObject(mapOf("hash" to JsonPrimitive(hash)))
    return JsonObject(images + (field to JsonArray(current + ref)))
}

/** [images] without the picture at [index] of [field]; a field left with none is dropped. */
internal fun withoutPicture(images: JsonObject, field: String, index: Int): JsonObject {
    val left = (images[field] as? JsonArray).orEmpty().filterIndexed { at, _ -> at != index }
    return JsonObject(if (left.isEmpty()) images - field else images + (field to JsonArray(left)))
}

/** [images] reduced to the picture at [index] of [field], to show that one picture. */
private fun onlyOne(images: JsonObject, field: String, index: Int): JsonObject =
    JsonObject(mapOf(field to JsonArray(listOf((images[field] as JsonArray)[index]))))

/** The pictures of one field of an item, each with a way to take it out, and a way to attach another. */
@Composable
fun PictureEditor(images: JsonObject, field: String, label: String, onChange: (JsonObject) -> Unit) {
    val picker = LocalImagePicker.current
    val loader = LocalPictures.current
    val scope = rememberCoroutineScope()
    var problem: String? by remember { mutableStateOf(null) }
    var large: ByteArray? by remember { mutableStateOf(null) }
    val refs = picturesOf(images, field)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (refs.isNotEmpty()) Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        refs.forEachIndexed { index, _ ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pictures(onlyOne(images, field, index), field, Modifier.weight(1f))
                TextButton(
                    { onChange(withoutPicture(images, field, index)) },
                    Modifier.heightIn(min = TOUCH_TARGET).testTag("picture-remove-$field-$index"),
                ) { Text("Tirar") }
            }
        }
        if (picker != null && loader != null) {
            OutlinedButton(
                {
                    scope.launch {
                        val bytes = picker() ?: return@launch
                        handle(loader.attach(bytes), bytes, { problem = it }, { large = it }) {
                            onChange(withPicture(images, field, it))
                        }
                    }
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("picture-add-$field"),
            ) { Text("Anexar imagem ($label)") }
        }
        large?.let { bytes ->
            Text(LARGE_NOTE, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({
                    large = null
                    scope.launch {
                        handle(checkNotNull(loader).attach(bytes, true), bytes, { problem = it }, {}) {
                            onChange(withPicture(images, field, it))
                        }
                    }
                }, Modifier.heightIn(min = TOUCH_TARGET).testTag("picture-large-yes-$field")) { Text("Anexar") }
                TextButton({ large = null }) { Text("Cancelar") }
            }
        }
        problem?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("picture-error-$field"))
        }
    }
}

private fun handle(
    result: Attached,
    bytes: ByteArray,
    onProblem: (String?) -> Unit,
    onLarge: (ByteArray) -> Unit,
    onStored: (String) -> Unit,
) {
    when (result) {
        is Attached.Stored -> {
            onProblem(null)
            onStored(result.hash)
        }

        Attached.Large -> onLarge(bytes)

        is Attached.Failed -> onProblem(result.message)
    }
}
