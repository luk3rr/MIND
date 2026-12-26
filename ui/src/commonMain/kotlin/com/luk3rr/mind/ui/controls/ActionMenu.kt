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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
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

/** The less used actions of a thing, behind one button that opens their list. */
@Composable
fun ActionMenu(
    actions: List<MenuAction>,
    tag: String,
    label: String = "Mais",
    expanded: MutableState<Boolean> = remember { mutableStateOf(false) },
) {
    var open by expanded
    Box {
        TextButton({ open = true }, Modifier.testTag(tag)) {
            Text(label)
            Icon(openIcon, contentDescription = null, Modifier.padding(start = Space.xs).size(14.dp))
        }
        DropdownMenu(open, { open = false }) {
            actions.forEach { action ->
                val colors = MaterialTheme.colorScheme
                val ink = if (action.destructive && action.enabled) colors.error else null
                DropdownMenuItem(
                    { if (ink == null) Text(action.label) else Text(action.label, color = ink) },
                    {
                        open = false
                        action.run()
                    },
                    Modifier.testTag(action.tag),
                    enabled = action.enabled,
                )
            }
        }
    }
}
