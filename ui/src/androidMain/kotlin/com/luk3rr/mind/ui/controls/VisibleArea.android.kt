/*
 * Filename: VisibleArea.android.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import android.graphics.Rect
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntRect

/**
 * Asked of the window the field is in, which may be that of a dialog: a popup that does not take the focus is drawn
 * over the keyboard, so it has to keep off it by itself.
 */
@Composable
internal actual fun rememberVisibleArea(): State<IntRect?> {
    val view = LocalView.current
    val area = remember(view) { mutableStateOf<IntRect?>(visibleArea(view)) }
    DisposableEffect(view) {
        // The keyboard comes, goes and changes its height, and the window pans, without anything being composed.
        val listener = ViewTreeObserver.OnPreDrawListener {
            area.value = visibleArea(view)
            true
        }
        view.viewTreeObserver.addOnPreDrawListener(listener)
        onDispose { view.viewTreeObserver.removeOnPreDrawListener(listener) }
    }
    return area
}

private fun visibleArea(view: View): IntRect {
    val frame = Rect().also(view::getWindowVisibleDisplayFrame)
    val onScreen = IntArray(2).also(view::getLocationOnScreen)
    val inWindow = IntArray(2).also(view::getLocationInWindow)
    frame.offset(inWindow[0] - onScreen[0], inWindow[1] - onScreen[1])
    return IntRect(frame.left, frame.top, frame.right, frame.bottom)
}
