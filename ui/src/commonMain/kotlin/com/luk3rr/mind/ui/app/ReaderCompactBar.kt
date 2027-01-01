/*
 * Filename: ReaderCompactBar.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.CoroutineScope

/** Narrower than this, without a keyboard, the reader is on a phone: the controls used less go behind a menu. */
internal val PHONE_READER = 600.dp

/** The controls of the reader on a narrow screen: the page, the letter of a flowing book and the menu of the rest. */
@Composable
internal fun ReaderCompactBar(model: ReaderModel, state: ToolbarState, scope: CoroutineScope) {
    var searching by remember(model) { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Group {
            PageField(model)
            Text("de ${model.total}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (model.flowing) Group { Letters(model) }
        ActionMenu(menuOf(model, state) { searching = !searching }, "reader-menu")
        if (searching || model.query.isNotEmpty()) Search(model, state, scope)
    }
}

private fun menuOf(model: ReaderModel, state: ToolbarState, search: () -> Unit) = listOfNotNull(
    MenuAction(if (state.panelOpen) "Ocultar painel" else "Sumário e marcações", "reader-panel") {
        model.side.shown = !state.panelOpen
    },
    MenuAction("Buscar", "reader-find", run = search),
    MenuAction(if (model.continuous) "Rolagem por página" else "Rolagem contínua", "reader-scrolling") {
        model.readContinuously(!model.continuous)
    },
    MenuAction("Ajustar à largura", "reader-fit", model.zoom != null, run = model::fit).takeUnless { model.flowing },
    MenuAction(if (model.ink.writing) "Parar de escrever" else "Escrever", "reader-write") {
        model.ink.write(!model.ink.writing)
    }.takeIf { model.ink.allowed },
)
