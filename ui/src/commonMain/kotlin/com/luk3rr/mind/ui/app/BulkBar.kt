/*
 * Filename: BulkBar.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // the bar names the file; the tags are only its input

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space

/** The test tags of the parts of a [BulkBar], which each list names its own way. */
internal class BulkBarTags(val bar: String, val count: String, val all: String, val cancel: String)

/** "1 selecionado", "3 selecionados". */
internal fun selectedText(count: Int) = if (count == 1) "1 selecionado" else "$count selecionados"

/**
 * The bar of every list whose things are marked to be changed at once, just above that list: how many are marked, what
 * can be done with them, the ways to mark more and to give up. [counted] is off while a list whose boxes are always
 * there has nothing marked; then only the ways to mark show. [onPage] is there for a list in pages.
 */
@Composable
internal fun BulkBar(
    count: Int,
    tags: BulkBarTags,
    onAll: () -> Unit,
    onCancel: () -> Unit,
    onPage: (() -> Unit)? = null,
    pageTag: String = "",
    counted: Boolean = count > 0,
    actions: @Composable FlowRowScope.() -> Unit,
) {
    Card(Modifier.fillMaxWidth().testTag(tags.bar)) {
        FlowRow(
            Modifier.padding(Space.s),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (counted) {
                Text(selectedText(count), Modifier.testTag(tags.count))
                actions()
            }
            onPage?.let { BulkLink("Selecionar a página", pageTag, it) }
            BulkLink("Selecionar todos", tags.all, onAll)
            if (counted) BulkLink("Cancelar seleção", tags.cancel, onCancel)
        }
    }
}

/** One thing done with the marked ones; a [destructive] one is written in the color of danger. */
@Composable
internal fun BulkAction(
    label: String,
    tag: String,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val modifier = Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)
    if (destructive) {
        DangerButton(onClick, modifier, enabled) { Text(label) }
    } else {
        OutlinedButton(onClick, modifier, enabled = enabled) { Text(label) }
    }
}

@Composable
private fun BulkLink(label: String, tag: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text(label) }
}
