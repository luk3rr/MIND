/*
 * Filename: ActionMenu.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // the menu names the file; the action is only its input

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.openIcon
import com.luk3rr.mind.ui.theme.Space

/** One thing of an [ActionMenu]; a [destructive] one is written in the color of danger. */
class MenuAction(
    val label: String,
    val tag: String,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val run: () -> Unit,
)

/** The labels of the buttons that only say there is more: their context menu needs no title. */
private const val PLAIN_LABEL = "Mais"

private val NAME_WIDTH = 280.dp

/**
 * The less used actions of a thing, behind one button that opens their list. Inside a [ContextMenuArea] they are also
 * its context menu.
 */
@Composable
fun ActionMenu(actions: List<MenuAction>, tag: String, label: String = PLAIN_LABEL) {
    // Outside a card or a row, the button itself is the thing with the context menu.
    if (LocalContextMenu.current == null) {
        ContextMenuArea { MenuButton(actions, tag, label) }
    } else {
        MenuButton(actions, tag, label)
    }
}

@Composable
private fun MenuButton(actions: List<MenuAction>, tag: String, label: String) {
    var open by remember { mutableStateOf(false) }
    val host = LocalContextMenu.current
    if (host != null) {
        SideEffect {
            host.actions = actions
            host.title = label.takeUnless { it == PLAIN_LABEL }
        }
        DisposableEffect(host) { onDispose { host.actions = emptyList() } }
    }
    Box {
        TextButton({ open = true }, Modifier.testTag(tag)) {
            Text(label)
            Icon(openIcon, contentDescription = null, Modifier.padding(start = Space.xs).size(14.dp))
        }
        if (open) MenuList(actions, null) { open = false }
    }
}

/**
 * The list of the actions, under what it is anchored to; [title] says what choosing one does, and [names] are those of
 * the thing that did not fit on it.
 */
@Composable
internal fun MenuList(actions: List<MenuAction>, title: String?, names: List<String> = emptyList(), close: () -> Unit) {
    DropdownMenu(true, close) {
        names.forEach {
            Text(
                it,
                Modifier.widthIn(max = NAME_WIDTH).padding(horizontal = Space.m, vertical = Space.xs)
                    .testTag("menu-name"),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        title?.let {
            Text(
                it,
                Modifier.padding(horizontal = Space.m, vertical = Space.xs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        actions.forEach { action ->
            val colors = MaterialTheme.colorScheme
            val ink = if (action.destructive && action.enabled) colors.error else null
            DropdownMenuItem(
                { if (ink == null) Text(action.label) else Text(action.label, color = ink) },
                {
                    close()
                    action.run()
                },
                Modifier.testTag(action.tag),
                enabled = action.enabled,
            )
        }
    }
}
