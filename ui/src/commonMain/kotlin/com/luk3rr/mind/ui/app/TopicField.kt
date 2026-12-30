/*
 * Filename: TopicField.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.listing.NaturalOrder
import com.luk3rr.mind.core.listing.sliceOf
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton

private const val SUGGESTIONS = 6

/** Reads the topics of the open workspace; `null` where there is none to suggest. */
val LocalTopicSource = staticCompositionLocalOf<(suspend () -> List<TopicInfo>)?> { null }

/** The topics worth suggesting for what was typed, the ones with more items first. */
internal fun suggestions(topics: List<TopicInfo>, typed: String, all: Boolean): List<TopicInfo> {
    if (typed.isBlank() && !all) return emptyList()
    val ordered = topics.sortedWith(
        compareByDescending<TopicInfo> {
            it.cards + it.questions
        }.thenBy(NaturalOrder) { it.name },
    )
    if (all) return ordered
    return sliceOf(ordered, typed, 1, SUGGESTIONS) { it.name }.items.filter { it.name != typed }
}

/**
 * The field of a topic: any text is fine, and the existing topics that match what was typed fill it in with a click.
 * "Ver todos" lists every one, for who does not remember the name.
 */
@Composable
internal fun TopicField(
    value: String,
    tag: String,
    label: String,
    placeholder: String? = null,
    onConfirm: (() -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    val source = LocalTopicSource.current
    val topics by produceState(emptyList<TopicInfo>(), source) { this.value = source?.invoke().orEmpty() }
    var all by remember { mutableStateOf(false) }
    OutlinedTextField(
        value,
        {
            all = false
            onChange(it)
        },
        Modifier.fillMaxWidth().testTag(tag),
        label = label.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        trailingIcon = if (topics.isEmpty()) {
            null
        } else {
            { TextButton({ all = !all }, Modifier.testTag("$tag-all")) { Text(if (all) "Fechar" else "Ver todos") } }
        },
        singleLine = true,
        onConfirm = onConfirm,
    )
    val shown = suggestions(topics, value, all)
    if (shown.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { topic ->
            OutlinedButton(
                {
                    all = false
                    onChange(topic.name)
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-${topic.id}"),
            ) { Text(topic.name) }
        }
    }
}
