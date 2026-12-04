/*
 * Filename: WorkspaceMenu.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.theme.Corners
import com.luk3rr.mind.ui.theme.LocalPalette
import kotlinx.coroutines.launch

const val WORKSPACE_MENU_TAG: String = "workspace-menu"

/**
 * The open workspace at the top of the side menu. Its list goes straight to another workspace, or back to the screen
 * where they are made, renamed, deleted, exported and imported.
 */
@Composable
internal fun WorkspaceMenu(model: AppModel, workspace: WorkspaceInfo, collapsed: Boolean) {
    var open by remember { mutableStateOf(false) }
    var others: List<WorkspaceInfo> by remember { mutableStateOf(emptyList()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(open) {
        if (open) {
            others = (model.core?.listWorkspaces() as? Result.Ok)?.data?.workspaces.orEmpty()
                .filter { it.id != workspace.id }
        }
    }
    Box {
        CurrentWorkspace(workspace.name, collapsed) { open = true }
        DropdownMenu(open, { open = false }) {
            others.forEach { other ->
                DropdownMenuItem(
                    { Text(other.name) },
                    {
                        open = false
                        scope.launch { model.open(other) }
                    },
                    Modifier.testTag("switch-workspace-${other.id}"),
                )
            }
            if (others.isNotEmpty()) HorizontalDivider()
            DropdownMenuItem(
                { Text("Gerenciar workspaces…") },
                {
                    open = false
                    scope.launch { model.backToWorkspaces() }
                },
                Modifier.testTag("back-to-workspaces"),
            )
        }
    }
}

/** The name of the open workspace or, while the menu is collapsed, the sign of switching to another. */
@Composable
private fun CurrentWorkspace(name: String, collapsed: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.control)).background(palette.panel)
            .border(1.dp, palette.line, RoundedCornerShape(Corners.control))
            .clickable(role = Role.DropdownList, onClick = onClick).heightIn(min = TOUCH_TARGET)
            .padding(horizontal = 10.dp).testTag(WORKSPACE_MENU_TAG)
            .semantics { contentDescription = "Workspace: $name" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.SpaceBetween,
    ) {
        if (collapsed) {
            // No letter of the name says anything by itself; the arrows say that there are others to go to.
            Icon(switchIcon, contentDescription = null, Modifier.size(18.dp), tint = palette.text)
        } else {
            Text(
                name,
                Modifier.weight(1f),
                color = palette.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(openIcon, contentDescription = null, Modifier.size(16.dp), tint = palette.muted)
        }
    }
}
