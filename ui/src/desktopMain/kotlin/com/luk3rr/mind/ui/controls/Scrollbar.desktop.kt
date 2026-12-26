/*
 * Filename: Scrollbar.desktop.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.HorizontalScrollbar as Bar

private const val IDLE_ALPHA = 0.45f

@Composable
actual fun GridScrollbar(state: LazyGridState, modifier: Modifier) {
    VerticalScrollbar(
        rememberScrollbarAdapter(state),
        modifier,
        style = barStyle(),
    )
}

@Composable
actual fun HorizontalScrollbar(state: ScrollState, modifier: Modifier) {
    if (!state.canScrollForward && !state.canScrollBackward) return
    Bar(rememberScrollbarAdapter(state), modifier, style = barStyle())
}

@Composable
private fun barStyle(): ScrollbarStyle {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    return LocalScrollbarStyle.current.copy(
        thickness = 10.dp,
        unhoverColor = ink.copy(alpha = IDLE_ALPHA),
        hoverColor = ink,
    )
}
