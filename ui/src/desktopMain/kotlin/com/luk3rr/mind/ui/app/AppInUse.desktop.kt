/*
 * Filename: AppInUse.desktop.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalWindowInfo

@Composable
internal actual fun appInUse(): () -> Boolean {
    val window = LocalWindowInfo.current
    return remember(window) { { window.isWindowFocused } }
}
