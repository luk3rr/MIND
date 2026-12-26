/*
 * Filename: TestBack.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/** What an Esc nothing used does on the desktop: it completes a back on the dispatcher of the window. */
class TestBack : NavigationEventInput() {
    private var handled = false

    override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
        handled = hasEnabledHandlers
    }

    @Composable
    fun Attach() {
        val dispatcher = LocalNavigationEventDispatcherOwner.current!!.navigationEventDispatcher
        DisposableEffect(dispatcher) {
            dispatcher.addInput(this@TestBack)
            onDispose { dispatcher.removeInput(this@TestBack) }
        }
    }

    /** `true` when something was there to step back from. */
    @OptIn(ExperimentalTestApi::class)
    fun ComposeUiTest.press(): Boolean {
        var used = false
        runOnIdle {
            used = handled
            if (used) dispatchOnBackCompleted()
        }
        waitForIdle()
        return used
    }
}
