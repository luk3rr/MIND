/*
 * Filename: LiveControlsTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.ui.app.DispositivosScreen
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SyncModel
import com.luk3rr.mind.ui.theme.MindTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The state of the exchange that happens by itself, and the buttons that stop it or do it now. */
@OptIn(ExperimentalTestApi::class)
class LiveControlsTest {
    private fun ComposeUiTest.open(live: LiveState): ScriptedSync {
        val sync = ScriptedSync(status().copy(live = live))
        show(ScriptedCore(ScriptedStudy(cards(1))), sync = sync)
        goTo(Section.DISPOSITIVOS)
        waitForIdle()
        return sync
    }

    @Test
    fun theFourStatesAreToldInWords() = runComposeUiTest {
        val sync = open(LiveState.LIVE)
        onNodeWithTag("live-state", useUnmergedTree = true).assertTextContains("Ao vivo", substring = true)
        for ((state, word) in listOf(
            LiveState.NO_PEER to "Sem aparelho por perto",
            LiveState.FAILING to "Com falha",
            LiveState.PAUSED to "Pausada",
        )) {
            sync.flow.value = sync.flow.value.copy(live = state)
            waitForIdle()
            onNodeWithTag("live-state", useUnmergedTree = true).assertTextContains(word, substring = true)
        }
    }

    @Test
    fun pausingAndResumingGoThroughTheSynchronization() = runComposeUiTest {
        val sync = open(LiveState.LIVE)
        onNodeWithTag("live-pause").performClick()
        waitForIdle()
        assertTrue("paused:true" in sync.calls)
        onNodeWithTag("live-state", useUnmergedTree = true).assertTextContains("Pausada", substring = true)
        onNodeWithTag("live-paused-note").assertIsDisplayed()
        onNodeWithTag("live-resume").performClick()
        waitForIdle()
        assertEquals("paused:false", sync.calls.last())
        onNodeWithTag("live-state", useUnmergedTree = true).assertTextContains("Ao vivo", substring = true)
    }

    @Test
    fun syncNowWorksWhilePausedAndAsksForEveryDevice() = runComposeUiTest {
        val sync = open(LiveState.PAUSED)
        onNodeWithTag("sync-now-all").performClick()
        waitForIdle()
        assertEquals("syncNow:null", sync.calls.last())
    }

    @Test
    fun theControlsFitANarrowWindow() = runComposeUiTest {
        val sync = ScriptedSync(status().copy(live = LiveState.PAUSED))
        setContent {
            MindTheme {
                Box(Modifier.width(360.dp).height(600.dp)) { DispositivosScreen(SyncModel(sync), { 0 }) }
            }
        }
        waitForIdle()
        onNodeWithTag("live-resume").performScrollTo().assertIsDisplayed()
        onNodeWithTag("sync-now-all").performScrollTo().assertIsDisplayed()
    }
}
