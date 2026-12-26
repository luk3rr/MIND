/*
 * Filename: TestBack.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

/** The back of the window [show] opened last. */
internal var shownBack = TestBack()

/** Esc with something open over the screen: what holds [inside] closes and the screen under it stays. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.escCloses(inside: String) {
    fun count() = onAllNodesWithTag(inside, useUnmergedTree = true).fetchSemanticsNodes().size
    fun titles() = onAllNodesWithTag(SCREEN_TITLE_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        .map { it.config.toString() }
    waitForIdle()
    assertTrue(count() > 0, "$inside was not open")
    val before = titles()
    assertTrue(with(shownBack) { press() }, "nothing took the Esc")
    assertEquals(0, count(), "$inside stayed open")
    assertEquals(before, titles(), "the screen under $inside moved")
}

/** For the tests that set their own content instead of [show]: gives that window a back too. */
@Composable
internal fun AttachBack() {
    val back = remember { TestBack() }
    shownBack = back
    back.Attach()
}
