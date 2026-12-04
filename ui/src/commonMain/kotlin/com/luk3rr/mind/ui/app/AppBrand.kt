/*
 * Filename: AppBrand.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap

/** What the platform tells the app about itself: its icon and the version that is running. */
data class AppBrand(val icon: ImageBitmap? = null, val version: String? = null)

val LocalBrand = staticCompositionLocalOf { AppBrand() }
