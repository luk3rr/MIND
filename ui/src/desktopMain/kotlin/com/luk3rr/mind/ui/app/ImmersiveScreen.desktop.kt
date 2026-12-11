/*
 * Filename: ImmersiveScreen.desktop.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

@Composable
internal actual fun ImmersiveScreen(on: Boolean) {
    val fullscreen = LocalWindowFullscreen.current ?: return
    DisposableEffect(fullscreen, on) {
        if (on) fullscreen(true)
        onDispose { if (on) fullscreen(false) }
    }
}
