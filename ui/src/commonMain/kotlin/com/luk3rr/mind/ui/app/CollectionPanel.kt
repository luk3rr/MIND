/*
 * Filename: CollectionPanel.kt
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
import com.luk3rr.mind.core.collections.CollectionView
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.ContextMenuArea
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.PanelRow
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

/**
 * The collections beside the workspaces: all of them, those in no collection and each collection with how many
 * workspaces it has. Choosing one narrows the list; [ask] opens the dialogs, and [onPicked] lets a drawer close.
 */
@Composable
internal fun CollectionPanel(
    model: CollectionsModel,
    total: Int,
    withoutCollection: Int,
    ask: (CollectionAction) -> Unit,
    onPicked: () -> Unit,
) {
    val view = model.view
    fun pick(choice: CollectionChoice) {
        model.choose(choice)
        onPicked()
    }
    Column(
        Modifier.fillMaxHeight().fillMaxWidth().background(LocalPalette.current.panel)
            .verticalScroll(rememberScrollState()).padding(Space.s).testTag("collection-panel"),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Text("Coleções", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(Space.xs))
        PanelRow(
            "Todos os workspaces",
            model.choice == CollectionChoice.Every,
            "collection-all",
            { pick(CollectionChoice.Every) },
            end = total.toString(),
        )
        PanelRow(
            "Sem coleção",
            model.choice == CollectionChoice.Unassigned,
            "collection-none",
            { pick(CollectionChoice.Unassigned) },
            end = withoutCollection.toString(),
        )
        view.collections.forEach { collection ->
            CollectionLine(
                collection,
                (model.choice as? CollectionChoice.One)?.uid == collection.uid,
                view.writable,
                ::pick,
                ask,
            )
        }
        if (view.writable) {
            TextButton({ ask(CollectionAction.New) }, Modifier.testTag("collection-new")) { Text("+ Nova coleção") }
        } else {
            Text(
                "O MIND só lê nesta pasta; as coleções não podem ser alteradas.",
                Modifier.padding(Space.xs).testTag("collection-readonly"),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun CollectionLine(
    collection: CollectionView,
    selected: Boolean,
    writable: Boolean,
    pick: (CollectionChoice) -> Unit,
    ask: (CollectionAction) -> Unit,
) {
    ContextMenuArea {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                PanelRow(
                    collection.name,
                    selected,
                    "collection-${collection.uid}",
                    { pick(CollectionChoice.One(collection.uid)) },
                    end = collection.workspaceIds.size.toString(),
                )
            }
            if (writable) {
                ActionMenu(
                    listOf(
                        MenuAction("Renomear", "collection-rename-${collection.uid}") {
                            ask(CollectionAction.Rename(collection))
                        },
                        MenuAction("Apagar", "collection-delete-${collection.uid}", destructive = true) {
                            ask(CollectionAction.Delete(collection))
                        },
                    ),
                    "collection-more-${collection.uid}",
                    "⋯",
                )
            }
        }
    }
}
