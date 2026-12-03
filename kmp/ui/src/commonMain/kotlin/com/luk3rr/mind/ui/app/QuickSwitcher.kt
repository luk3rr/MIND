/*
 * Filename: QuickSwitcher.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // the file is about the dialog, not the state it keeps

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.listing.sliceOf
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton

/**
 * "Ir para": Ctrl+S asks which section to go to. The window of the app passes its keys to [onKey], so the shortcut
 * works wherever the focus is; it does nothing while no workspace is open.
 */
class QuickSwitch {
    var open by mutableStateOf(false)
        private set

    /** Whether there is a screen with sections to go to. */
    private var available = false

    fun onKey(event: KeyEvent): Boolean {
        val asked = event.key == Key.S && (event.isCtrlPressed || event.isMetaPressed)
        if (!asked || event.type != KeyEventType.KeyDown) return false
        return show()
    }

    /** Opens the switcher; `false` where there is nowhere to go. */
    fun show(): Boolean {
        if (available) open = true
        return available
    }

    fun close() {
        open = false
    }

    internal fun attach() {
        available = true
    }

    internal fun detach() {
        available = false
        open = false
    }
}

/** The switcher of the window; `null` where there is no keyboard to ask for it. */
val LocalQuickSwitch = staticCompositionLocalOf<QuickSwitch?> { null }

/** The dialog of the switcher over the screens of a workspace, while it is open. */
@Composable
internal fun QuickSwitcher(sections: List<Section>, onGo: (Section) -> Unit) {
    val switch = LocalQuickSwitch.current ?: return
    DisposableEffect(switch) {
        switch.attach()
        onDispose(switch::detach)
    }
    if (!switch.open) return
    SwitchDialog(sections, switch::close) {
        switch.close()
        onGo(it)
    }
}

/** Type to filter the sections; the arrows choose one and Enter goes there. */
@Composable
private fun SwitchDialog(sections: List<Section>, onClose: () -> Unit, onGo: (Section) -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(0) }
    val matches = sliceOf(sections, query, 1, sections.size) { pathOf(it) }.items
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Ir para") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    query,
                    {
                        query = it
                        chosen = 0
                    },
                    Modifier.fillMaxWidth().focusRequester(focus).testTag("switch-query").onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionDown -> chosen = (chosen + 1).coerceAtMost(matches.lastIndex)
                            Key.DirectionUp -> chosen = (chosen - 1).coerceAtLeast(0)
                            Key.Enter -> matches.getOrNull(chosen)?.let(onGo)
                            else -> return@onPreviewKeyEvent false
                        }
                        true
                    },
                    label = { Text("Digite para filtrar as seções") },
                    singleLine = true,
                )
                // Asked from inside the dialog: from outside, the field would not be there yet.
                LaunchedEffect(Unit) { focus.requestFocus() }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    matches.forEachIndexed { index, section ->
                        FilterChip(
                            index == chosen,
                            { onGo(section) },
                            { Text(pathOf(section)) },
                            Modifier.fillMaxWidth().heightIn(min = TOUCH_TARGET).testTag("switch-${section.name}"),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Fechar") } },
    )
}
