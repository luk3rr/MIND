/*
 * Filename: LiveRefreshTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.sync.DataChanged
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun change(workspaceId: Int?) = DataChanged("sync", workspaceId, setOf("item"), null)

@OptIn(ExperimentalTestApi::class)
class LiveRefreshTest {
    @Test
    fun todayReadsAgainWhenAnotherDeviceChangedTheOpenWorkspace() = runComposeUiTest {
        val study = ScriptedStudy(cards(1))
        val sync = ScriptedSync(status())
        show(ScriptedCore(study), sync = sync)
        val before = study.todayReads

        runBlocking { sync.changes.emit(change(workspaceId = 1)) }
        waitUntil(timeoutMillis = 5_000) { study.todayReads > before }

        assertTrue(study.todayReads > before)
    }

    @Test
    fun aChangeOfAnotherWorkspaceDoesNotReadAgain() = runComposeUiTest {
        val study = ScriptedStudy(cards(1))
        val sync = ScriptedSync(status())
        show(ScriptedCore(study), sync = sync)
        val before = study.todayReads

        runBlocking { sync.changes.emit(change(workspaceId = 99)) }
        waitForIdle()
        mainClock.advanceTimeBy(2_000)
        waitForIdle()

        assertEquals(before, study.todayReads)
    }

    @Test
    fun aBurstOfChangesReadsOnceMoreAtMostPerSecond() = runComposeUiTest {
        val study = ScriptedStudy(cards(1))
        val sync = ScriptedSync(status())
        show(ScriptedCore(study), sync = sync)
        val before = study.todayReads

        runBlocking { repeat(10) { sync.changes.emit(change(workspaceId = 1)) } }
        waitUntil(timeoutMillis = 5_000) { study.todayReads > before }
        waitForIdle()

        assertTrue(study.todayReads - before <= 2, "${study.todayReads - before} reads for one burst")
    }

    @Test
    fun theCardBeingAnsweredStaysWhenSomethingChangesElsewhere() = runComposeUiTest {
        val study = ScriptedStudy(cards(1, 2))
        val sync = ScriptedSync(status())
        show(ScriptedCore(study), sync = sync)
        goTo(Section.ESTUDAR)
        waitForIdle()
        onNodeWithText("Pergunta 1").assertIsDisplayed()
        val asked = study.asked.size

        runBlocking { sync.changes.emit(change(workspaceId = 1)) }
        waitForIdle()
        mainClock.advanceTimeBy(2_000)
        waitForIdle()

        onNodeWithText("Pergunta 1").assertIsDisplayed()
        assertEquals(asked, study.asked.size, "no other card was asked for")
    }
}
