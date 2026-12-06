/*
 * Filename: TagPicker.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

/** The tags of [known] free to add to [selected] that fit [typed]: those that start with it first, then the rest. */
fun suggestTags(known: List<String>, selected: List<String>, typed: String): List<String> {
    val wanted = typed.trim()
    val free = known.filter { tag -> selected.none { it.equals(tag, ignoreCase = true) } }
    if (wanted.isEmpty()) return free
    val (starting, containing) = free.filter { it.contains(wanted, ignoreCase = true) }
        .partition { it.startsWith(wanted, ignoreCase = true) }
    return starting + containing
}

/** The tag to keep for what was typed: the spelling that already exists, if any, or the text trimmed. */
fun canonicalTag(known: List<String>, typed: String): String {
    val text = typed.trim()
    return known.firstOrNull { it.equals(text, ignoreCase = true) } ?: text
}

/**
 * The tags of a thing, to choose among those [known] with one click or while typing, and to type new ones. Pure state
 * of the caller: [selected] is what is on the thing, [typed] the text of the field. A tag already in [selected], in any
 * case, is never offered nor added again. Keys: Enter adds the suggestion the arrows chose or else the typed text; the
 * letters only type. [onAdd] gets the tag already in its canonical spelling.
 */
@Suppress("LongParameterList") // the state of the caller and its two actions
@Composable
fun TagPicker(
    selected: List<String>,
    known: List<String>,
    typed: String,
    onTyped: (String) -> Unit,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "tag",
    label: String = "Tags",
) {
    val suggestions = suggestTags(known, selected, typed)
    var chosen by remember(typed, selected) { mutableIntStateOf(NONE) }
    fun add(tag: String) {
        val tagged = canonicalTag(known, tag)
        if (tagged.isNotEmpty() &&
            selected.none { it.equals(tagged, ignoreCase = true) }
        ) {
            onAdd(tagged)
        } else {
            onTyped("")
        }
    }
    fun enter() = add(suggestions.getOrNull(chosen) ?: typed)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            OutlinedTextField(
                typed,
                onTyped,
                Modifier.weight(1f).testTag("$testTag-new-tag").onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> chosen = (chosen + 1).coerceAtMost(suggestions.lastIndex)
                        Key.DirectionUp -> chosen = (chosen - 1).coerceAtLeast(NONE)
                        Key.Enter, Key.NumPadEnter -> enter()
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                },
                label = { Text(label) },
                placeholder = { Text("Nova tag") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { enter() }),
                singleLine = true,
            )
            OutlinedButton(::enter, Modifier.testTag("$testTag-add-tag"), enabled = typed.isNotBlank()) {
                Text("Adicionar")
            }
        }
        if (suggestions.isNotEmpty()) Suggestions(suggestions, typed.isBlank(), chosen, testTag, ::add)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            selected.forEachIndexed { index, tag ->
                OutlinedButton({ onRemove(tag) }, Modifier.testTag("$testTag-tag-$index")) { Text("#$tag ×") }
            }
        }
    }
}

/** With nothing typed, every free tag as a button to click; while typing, the ones that fit as a list. */
@Composable
private fun Suggestions(
    suggestions: List<String>,
    all: Boolean,
    chosen: Int,
    testTag: String,
    onPick: (String) -> Unit,
) {
    if (all) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(
                "Já usadas (clique para adicionar)",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                suggestions.forEachIndexed { index, tag ->
                    TextButton({ onPick(tag) }, Modifier.testTag("$testTag-suggest-$index")) { Text("+ #$tag") }
                }
            }
        }
        return
    }
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth().testTag("$testTag-suggestions")) {
        suggestions.forEachIndexed { index, tag ->
            Text(
                "#$tag",
                Modifier.fillMaxWidth()
                    .background(if (index == chosen) palette.line else palette.raised)
                    .clickable { onPick(tag) }
                    .padding(horizontal = Space.m, vertical = Space.s)
                    .testTag("$testTag-suggest-$index"),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private const val NONE = -1
