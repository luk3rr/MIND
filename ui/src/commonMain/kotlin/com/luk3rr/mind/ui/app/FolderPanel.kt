/*
 * Filename: FolderPanel.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.contract.FolderChoice
import com.luk3rr.mind.core.contract.FolderView
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.PanelRow
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

/**
 * The folders beside the materials: all of them, those with no folder and each folder with how many materials it
 * has. Choosing one narrows the table; [ask] opens the dialogs, and [onPicked] lets a drawer close.
 */
@Composable
internal fun FolderPanel(model: BibliotecaModel, canWrite: Boolean, ask: (FolderAction) -> Unit, onPicked: () -> Unit) {
    val narrowing = model.narrowing
    val current = narrowing.filter.folder
    fun pick(choice: FolderChoice?) {
        model.chooseFolder(choice)
        onPicked()
    }
    Column(
        Modifier.fillMaxHeight().fillMaxWidth().background(LocalPalette.current.panel)
            .verticalScroll(rememberScrollState()).padding(Space.s).testTag("folder-panel"),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Text("Pastas", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(Space.xs))
        PanelRow("Todos os materiais", current == null, "folder-all", { pick(null) }, end = narrowing.total.toString())
        PanelRow(
            MaterialFilterState.NO_FOLDER,
            current?.none == true,
            "folder-none",
            { pick(FolderChoice(none = true)) },
            end = narrowing.withoutFolder.toString(),
        )
        narrowing.folders.forEach { folder ->
            FolderLine(folder, current?.folderId == folder.id, canWrite, ::pick, ask)
        }
        if (canWrite) {
            TextButton({ ask(FolderAction.New) }, Modifier.testTag("folder-new")) { Text("+ Nova pasta") }
        }
    }
}

@Composable
private fun FolderLine(
    folder: FolderView,
    selected: Boolean,
    canWrite: Boolean,
    pick: (FolderChoice?) -> Unit,
    ask: (FolderAction) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            PanelRow(
                folder.name,
                selected,
                "folder-${folder.id}",
                { pick(FolderChoice(folder.id)) },
                end = folder.materialCount.toString(),
            )
        }
        if (canWrite) {
            ActionMenu(
                listOf(
                    MenuAction("Renomear", "folder-rename-${folder.id}") { ask(FolderAction.Rename(folder)) },
                    MenuAction("Apagar", "folder-delete-${folder.id}", destructive = true) {
                        ask(FolderAction.Delete(folder))
                    },
                ),
                "folder-more-${folder.id}",
                "⋯",
            )
        }
    }
}
