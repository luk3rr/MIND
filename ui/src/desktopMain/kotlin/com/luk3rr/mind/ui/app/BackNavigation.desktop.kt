/*
 * Filename: BackNavigation.desktop.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/**
 * A desktop window has no back button: Esc is it. Compose sends an Esc nothing used to the dispatcher of the window,
 * where an open dialog or menu registered after the screen and so is closed first.
 */
@Composable
internal actual fun SystemBack(enabled: Boolean, onBack: () -> Unit) = NavigationBackHandler(
    rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = enabled,
    onBackCompleted = onBack,
)

/** The window of the desktop draws its own title bar. */
@Composable
internal actual fun SystemBarsLook(dark: Boolean) = Unit
