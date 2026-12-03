/*
 * Filename: MindTheme.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val dark =
    darkColorScheme(
        primary = Color(0xFFBD93F9),
        onPrimary = Color(0xFF282A36),
        background = Color(0xFF1E1F29),
        onBackground = Color(0xFFF8F8F2),
        surface = Color(0xFF282A36),
        onSurface = Color(0xFFF8F8F2),
        surfaceVariant = Color(0xFF303243),
        onSurfaceVariant = Color(0xFFA4A9C3),
        outline = Color(0xFF44475A),
        error = Color(0xFFFF6E6E),
        secondaryContainer = Color(0xFF44337A),
        onSecondaryContainer = Color(0xFFF8F8F2),
    )

private val light =
    lightColorScheme(
        primary = Color(0xFF6F42C1),
        onPrimary = Color(0xFFFFFFFF),
        background = Color(0xFFF3F5F7),
        onBackground = Color(0xFF1F2328),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1F2328),
        surfaceVariant = Color(0xFFEEF1F4),
        // Cards, menus and dialogs: white like the panels of the Electron app, not the tint of the default palette.
        surfaceContainerLow = Color(0xFFFFFFFF),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFFFFFFF),
        surfaceContainerHighest = Color(0xFFFFFFFF),
        onSurfaceVariant = Color(0xFF5B6472),
        outline = Color(0xFFD8DDE3),
        error = Color(0xFFC62828),
        secondaryContainer = Color(0xFF5B3FA8),
        onSecondaryContainer = Color(0xFFFFFFFF),
    )

/** The theme of the app: the palette of the Electron app, dark or light like the system. */
@Composable
fun MindTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) dark else light, content = content)
}
