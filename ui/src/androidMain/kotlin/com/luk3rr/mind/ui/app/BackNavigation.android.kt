/*
 * Filename: BackNavigation.android.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
internal actual fun SystemBack(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

/**
 * The bars of the system are transparent over the background of the app, with icons that can be read on it: light on
 * the dark theme, dark on the light one, whatever the theme of the device.
 */
@Composable
internal actual fun SystemBarsLook(dark: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LaunchedEffect(activity, dark) { activity.enableEdgeToEdge(barStyle(dark), barStyle(dark)) }
}

/** Transparent bars; the icons are light over a dark app ([SystemBarStyle.dark]) and dark over a light one. */
internal fun barStyle(dark: Boolean): SystemBarStyle = if (dark) {
    SystemBarStyle.dark(Color.TRANSPARENT)
} else {
    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
}
