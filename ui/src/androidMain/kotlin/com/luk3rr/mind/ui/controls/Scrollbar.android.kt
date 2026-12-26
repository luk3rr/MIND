/*
 * Filename: Scrollbar.android.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A touch screen scrolls by flinging the grid itself. */
@Composable
actual fun GridScrollbar(state: LazyGridState, modifier: Modifier) = Unit

@Composable
actual fun HorizontalScrollbar(state: ScrollState, modifier: Modifier) = Unit
