/*
 * Filename: SyncIndicatorTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.sync.Direction
import com.luk3rr.mind.core.sync.ExchangeItems
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.FileState
import com.luk3rr.mind.core.sync.FilesStatus
import com.luk3rr.mind.core.sync.HistoryEntry
import com.luk3rr.mind.core.sync.HistoryKind
import com.luk3rr.mind.core.sync.HistoryResult
import com.luk3rr.mind.core.sync.KindSummary
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.core.sync.SyncHistory
import com.luk3rr.mind.core.sync.SyncProblem
import com.luk3rr.mind.core.sync.SyncStatus
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.STATUS_BAR_TAG
import com.luk3rr.mind.ui.app.SYNC_INDICATOR_TAG
import com.luk3rr.mind.ui.app.SyncIndicator
import com.luk3rr.mind.ui.app.fileLines
import com.luk3rr.mind.ui.app.syncIndicator
import com.luk3rr.mind.ui.app.updateLine
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun live(state: LiveState = LiveState.LIVE) = status().copy(live = state)

private fun file(stage: FileStage, done: Long = 0) = FileState("1/$stage", "1", "Apostila", 100, stage, done)

private fun received(result: HistoryResult = HistoryResult.DONE) = HistoryEntry(
    "1",
    NOW,
    "tablet",
    "Tablet-Lucas",
    Direction.RECEIVED,
    result,
    items = ExchangeItems(listOf(KindSummary(HistoryKind.CARD, 3), KindSummary(HistoryKind.MATERIAL, 1))),
)

/** The icon of synchronization in the status bar: which state it shows and what its panel says and does. */
// One test for each thing the icon and its panel do.
@Suppress("TooManyFunctions")
@OptIn(ExperimentalTestApi::class)
class SyncIndicatorTest {
    private fun of(status: SyncStatus, files: FilesStatus = FilesStatus(), done: Boolean = false) =
        syncIndicator(status, files, done)

    @Test
    fun theFirstStateThatAppliesIsShown() {
        assertEquals(SyncIndicator.OFF, of(status(enabled = false, devices = emptyList())))
        assertEquals(SyncIndicator.NOT_PAIRED, of(status(devices = emptyList())))
        assertEquals(SyncIndicator.UP_TO_DATE, of(live()))
        assertEquals(SyncIndicator.DONE, of(live(), done = true))
        assertEquals(SyncIndicator.SEARCHING, of(live(LiveState.NO_PEER)))
        assertEquals(SyncIndicator.DONE, of(live(LiveState.NO_PEER), done = true))
        assertEquals(SyncIndicator.PAUSED, of(live(LiveState.PAUSED), done = true))
        assertEquals(SyncIndicator.SYNCING, of(live(LiveState.PAUSED).copy(exchanging = true)))
        val arriving = FilesStatus(true, listOf(file(FileStage.FETCHING)))
        assertEquals(SyncIndicator.SYNCING, of(live(), arriving))
        assertEquals(SyncIndicator.ATTENTION, of(live(LiveState.FAILING)))
        val failed = status(devices = listOf(device(online = false, problem = SyncProblem("x", NOW))))
        assertEquals(SyncIndicator.ATTENTION, of(failed.copy(live = LiveState.NO_PEER), done = true))
        assertEquals(SyncIndicator.ATTENTION, of(live(), FilesStatus(false, listOf(file(FileStage.NO_SPACE)))))
        // What only waits to be asked for, or for a device to come back, is not a problem.
        val waiting = FilesStatus(false, listOf(file(FileStage.TOO_LARGE), file(FileStage.WAITING)))
        assertEquals(SyncIndicator.UP_TO_DATE, of(live(), waiting))
    }

    @Test
    fun theSummaryIsToldInPlainWords() {
        val files = FilesStatus(
            true,
            listOf(file(FileStage.FETCHING, 40), file(FileStage.QUEUED), file(FileStage.TOO_LARGE)),
        )
        assertEquals(
            listOf("Baixando Apostila, 40%", "1 arquivo na fila", "1 arquivo acima de 200 MB"),
            fileLines(files),
        )
        assertEquals("↓ Recebido: 3 cards, 1 material", updateLine(received(), withDevice = false))
        assertEquals("✕ Troca falhou (Tablet-Lucas)", updateLine(received(HistoryResult.FAILED), withDevice = true))
    }

    private val back = TestBack()

    private fun ComposeUiTest.open(initial: SyncStatus = live(), width: Int = 1000): ScriptedSync {
        val sync = ScriptedSync(initial).apply { past = SyncHistory(NOW, listOf(received())) }
        show(ScriptedCore(ScriptedStudy(cards(1))), width = width, sync = sync, back = back)
        waitForIdle()
        return sync
    }

    private fun ComposeUiTest.openPanel() {
        onNodeWithTag(SYNC_INDICATOR_TAG).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.icon(state: SyncIndicator) =
        onNodeWithTag("sync-icon-${state.name}", useUnmergedTree = true)

    @Test
    fun theButtonFollowsTheStateAndSaysItInWords() = runComposeUiTest {
        val sync = open()
        onNodeWithTag(SYNC_INDICATOR_TAG).assertContentDescriptionEquals("Sincronização: em dia")
        sync.flow.value = live(LiveState.PAUSED)
        waitForIdle()
        onNodeWithTag(SYNC_INDICATOR_TAG).assertContentDescriptionEquals("Sincronização: pausada")
        // The turning icon never rests, so the clock is moved by hand.
        mainClock.autoAdvance = false
        sync.flow.value = live().copy(exchanging = true)
        mainClock.advanceTimeBy(100)
        icon(SyncIndicator.SYNCING).assertExists()
    }

    @Test
    fun anExchangeThatWorkedIsConfirmedForAMoment() = runComposeUiTest {
        val sync = open()
        mainClock.autoAdvance = false
        sync.flow.value = live().copy(devices = listOf(device().copy(lastSyncAtMs = NOW + 1)))
        mainClock.advanceTimeBy(100)
        icon(SyncIndicator.DONE).assertExists()
        mainClock.advanceTimeBy(4_000)
        icon(SyncIndicator.UP_TO_DATE).assertExists()
    }

    @Test
    fun theIconStandsInTheMiddleOfTheBar() = runComposeUiTest {
        open()
        val bar = onNodeWithTag(STATUS_BAR_TAG).getUnclippedBoundsInRoot()
        val drawn = icon(SyncIndicator.UP_TO_DATE).getUnclippedBoundsInRoot()
        assertTrue(abs(((bar.top + bar.bottom) / 2 - (drawn.top + drawn.bottom) / 2).value) <= 0.5f, "$bar $drawn")
    }

    @Test
    fun thePanelSumsUpDevicesAndUpdatesAndEscClosesOnlyIt() = runComposeUiTest {
        open()
        openPanel()
        onNodeWithTag("sync-panel-title", useUnmergedTree = true).assertTextContains("Em dia")
        onNodeWithTag("sync-panel-device", useUnmergedTree = true).assertTextContains("online", substring = true)
        onNodeWithTag("sync-panel-update", useUnmergedTree = true)
            .assertTextContains("↓ Recebido: 3 cards, 1 material")
        // Esc on the desktop and back on Android: only the panel closes.
        assertTrue(with(back) { press() })
        onNodeWithTag("$SYNC_INDICATOR_TAG-panel").assertDoesNotExist()
        onNodeWithTag(SYNC_INDICATOR_TAG).assertIsDisplayed()
    }

    @Test
    fun thePanelSynchronizesAndPauses() = runComposeUiTest {
        val sync = open()
        openPanel()
        onNodeWithTag("sync-panel-now").performClick()
        waitForIdle()
        assertEquals("syncNow:null", sync.calls.last())
        onNodeWithTag("sync-panel-pause").performClick()
        waitForIdle()
        assertTrue("paused:true" in sync.calls)
        onNodeWithTag("sync-panel-pause").performClick()
        waitForIdle()
        assertTrue("paused:false" in sync.calls)
    }

    @Test
    fun thePanelLeadsToTheSynchronizationScreen() = runComposeUiTest {
        open()
        openPanel()
        onNodeWithTag("sync-panel-settings").performClick()
        waitForIdle()
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextContains("Dispositivos")
    }

    @Test
    fun turnedOffItOffersToTurnOn() = runComposeUiTest {
        val sync = open(status(enabled = false, devices = emptyList()))
        openPanel()
        onNodeWithTag("sync-panel-enable").performClick()
        waitForIdle()
        assertTrue("enabled:true" in sync.calls)
    }

    @Test
    fun withoutDevicesItOffersToPair() = runComposeUiTest {
        val sync = open(status(devices = emptyList()))
        openPanel()
        onNodeWithTag("sync-panel-pair").performClick()
        waitForIdle()
        assertTrue("offer" in sync.calls)
        onNodeWithTag("$SYNC_INDICATOR_TAG-panel").assertDoesNotExist()
    }

    @Test
    fun aNarrowWindowHasNoIcon() = runComposeUiTest {
        open(width = 600)
        assertEquals(0, onAllNodesWithTag(SYNC_INDICATOR_TAG).fetchSemanticsNodes().size)
    }
}
