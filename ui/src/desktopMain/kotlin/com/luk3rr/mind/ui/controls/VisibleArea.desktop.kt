/*
 * Filename: VisibleArea.desktop.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntRect

/** The computer has no keyboard on the screen. */
@Composable
internal actual fun rememberVisibleArea(): State<IntRect?> = remember { mutableStateOf(null) }
