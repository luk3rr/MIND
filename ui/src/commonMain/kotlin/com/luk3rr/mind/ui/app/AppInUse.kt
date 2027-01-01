/*
 * Filename: AppInUse.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable

/**
 * Tells whether the person has this window of the app in use, read from Compose state so that a change is noticed: on
 * the desktop the window has the focus; on Android the app is on the screen in front, with or without a menu or a
 * dialog of its own over it (which takes the focus of the window there).
 */
@Composable
internal expect fun appInUse(): () -> Boolean
