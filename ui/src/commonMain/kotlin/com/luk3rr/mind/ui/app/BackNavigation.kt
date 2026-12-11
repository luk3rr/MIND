/*
 * Filename: BackNavigation.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/**
 * The back button of the system (Android) while [enabled]; elsewhere nothing. When it is not enabled the system keeps
 * the button, so the app closes.
 */
@Composable
internal expect fun SystemBack(enabled: Boolean, onBack: () -> Unit)

/** How the bars of the system look: light icons over the dark theme, dark icons over the light one. */
@Composable
internal expect fun SystemBarsLook(dark: Boolean)

/**
 * Esc on a desktop window, when nothing inside the window used it (a field, a dialog, the reader): the same step back
 * as the back button of Android. The window hands its leftover keys to [onKey].
 */
class BackKey {
    private val steps = mutableListOf<() -> Unit>()

    /** What Esc does now: the step added last, so what is on top steps back first. */
    internal val step: (() -> Unit)? get() = steps.lastOrNull()

    internal fun add(step: () -> Unit) {
        steps.add(step)
    }

    internal fun remove(step: () -> Unit) {
        steps.remove(step)
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.key != Key.Escape || event.type != KeyEventType.KeyDown) return false
        val action = step ?: return false
        action()
        return true
    }
}

internal val LocalBackKey = compositionLocalOf<BackKey?> { null }

/** One step back, by the back button of Android or by Esc on the desktop, while [enabled]. */
@Composable
internal fun BackStep(enabled: Boolean, onBack: () -> Unit) {
    SystemBack(enabled, onBack)
    val keys = LocalBackKey.current ?: return
    val current by rememberUpdatedState(onBack)
    DisposableEffect(keys, enabled) {
        val step = { current() }
        if (enabled) keys.add(step)
        onDispose { keys.remove(step) }
    }
}

/**
 * Closes what is open over the screen of a section, the most recent first; `null` when nothing is open. Choosing a
 * section in the menu closes all of them at once ([ShellModels.closeSubScreens]).
 */
internal fun ShellModels.closerOfSubScreen(): (() -> Unit)? = when {
    setup.step != null -> setup::close
    pendente != null -> ::closePending
    pretest != null -> ::closePretest
    planning.board != null -> planning::closeBoard
    sync != null && sync.view != SyncView.Devices -> sync::back
    biblioteca.view != LibraryView.Materials -> biblioteca::back
    revisao.view != ReviewView.Runs -> revisao::back
    importer.active -> importer::abandon
    else -> null
}
