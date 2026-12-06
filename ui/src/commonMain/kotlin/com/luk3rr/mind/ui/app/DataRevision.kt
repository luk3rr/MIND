/*
 * Filename: DataRevision.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.compositionLocalOf

/**
 * A number that goes up when another device changed what the open workspace (or the planning) shows. A screen puts it
 * in the key of the effect that reads its data, so that it reads again, and only while it is on the screen.
 */
val LocalDataRevision = compositionLocalOf { 0 }

/** The least time between two readings caused by changes from other devices, so a busy exchange does not flood. */
internal const val REFRESH_GAP_MS = 1_000L
