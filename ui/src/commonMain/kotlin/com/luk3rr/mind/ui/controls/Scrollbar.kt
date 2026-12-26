/*
 * Filename: Scrollbar.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A bar at the side of a long grid that can be dragged, where the platform has a mouse; nothing on a touch screen. */
@Composable
expect fun GridScrollbar(state: LazyGridState, modifier: Modifier = Modifier)

/** A bar under content wider than the screen, shown only while there is something to scroll to; desktop only. */
@Composable
expect fun HorizontalScrollbar(state: ScrollState, modifier: Modifier = Modifier)
