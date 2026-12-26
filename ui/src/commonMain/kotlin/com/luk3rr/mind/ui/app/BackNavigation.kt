/*
 * Filename: BackNavigation.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable

/**
 * One step back while [enabled]: the back button of Android, or Esc on the desktop. What was composed last answers
 * first, so a dialog or a menu closes before the screen under it moves.
 */
@Composable
internal expect fun SystemBack(enabled: Boolean, onBack: () -> Unit)

/** How the bars of the system look: light icons over the dark theme, dark icons over the light one. */
@Composable
internal expect fun SystemBarsLook(dark: Boolean)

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
