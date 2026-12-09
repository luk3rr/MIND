/*
 * Filename: BackNavigation.desktop.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable

/** A desktop window has no back button; Esc steps back through [BackKey]. */
@Composable
internal actual fun SystemBack(enabled: Boolean, onBack: () -> Unit) = Unit

/** The window of the desktop draws its own title bar. */
@Composable
internal actual fun SystemBarsLook(dark: Boolean) = Unit
