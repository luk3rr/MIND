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
    internal var step: (() -> Unit)? = null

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
        if (enabled) keys.step = step
        onDispose { if (keys.step === step) keys.step = null }
    }
}

/**
 * Closes what is open over the screen of a section, the most recent first; `null` when nothing is open. Choosing a
 * section in the menu closes all of them at once ([ShellModels.closeSubScreens]).
 */
internal fun ShellModels.closerOfSubScreen(acervo: AcervoModel): (() -> Unit)? = when {
    reader != null -> ::closeReader
    acervo.reading != null -> acervo::closeReading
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
