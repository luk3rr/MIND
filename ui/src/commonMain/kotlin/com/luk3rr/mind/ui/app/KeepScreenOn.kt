/*
 * Filename: KeepScreenOn.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable

/** Keeps the screen from turning off while [on]; where the screen turning off stops nothing, it does nothing. */
@Composable
internal expect fun KeepScreenOn(on: Boolean)
