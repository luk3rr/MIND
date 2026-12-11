/*
 * Filename: ImmersiveScreen.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Puts the window of a desktop in full screen and takes it back to how it was; each window provides its own. Android
 * needs nothing here.
 */
val LocalWindowFullscreen = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

/** While [on], the app takes the whole screen of the device: no system bars on Android, a full screen window on PC. */
@Composable
internal expect fun ImmersiveScreen(on: Boolean)
