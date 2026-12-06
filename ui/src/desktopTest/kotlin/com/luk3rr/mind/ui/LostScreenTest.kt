/*
 * Filename: LostScreenTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.sync.HistoryKind
import com.luk3rr.mind.core.sync.LostList
import com.luk3rr.mind.core.sync.LostVersion
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertTrue

private fun lostVersion(
    name: String,
    kind: HistoryKind = HistoryKind.CARD,
    device: String = "Notebook",
    changed: List<String> = listOf("payload_json"),
    ago: Long = 0,
) = LostVersion("k-$name", "sync-1", "Biologia", kind, name, device, NOW - ago - 60_000, NOW - ago, changed)

@OptIn(ExperimentalTestApi::class)
class LostScreenTest {
    private fun ComposeUiTest.open(sync: ScriptedSync) {
        show(ScriptedCore(ScriptedStudy(cards(1))), sync = sync)
        goTo(Section.DISPOSITIVOS)
        waitForIdle()
        onNodeWithTag("sync-lost").performClick()
        waitForIdle()
    }

    @Test
    fun theVersionsThatLostAreListedWithWhoWroteThemAndWhatDiffers() = runComposeUiTest {
        val sync = ScriptedSync(status())
        sync.lostNow = LostList(
            NOW,
            listOf(
                lostVersion("Qual a função do complexo de Golgi?"),
                lostVersion("Genética", HistoryKind.TOPIC, "Tablet", listOf("name"), ago = 86_400_000L),
            ),
        )
        open(sync)
        onNodeWithText("Versões substituídas").assertIsDisplayed()
        onNodeWithText("Qual a função do complexo de Golgi?").assertIsDisplayed()
        onNodeWithText("Genética").assertIsDisplayed()
        onNodeWithText("Diferia em: texto").assertIsDisplayed()
        onNodeWithText("Diferia em: nome").assertIsDisplayed()
        assertTrue("lost:1" in sync.calls, "the open workspace is asked for")
    }

    @Test
    fun withNothingReplacedTheScreenSaysSoAndGoesBack() = runComposeUiTest {
        open(ScriptedSync(status()))
        onNodeWithTag("lost-empty").assertIsDisplayed()
        onNodeWithTag("lost-empty-back").performClick()
        waitForIdle()
        onNodeWithTag("sync-lost").assertIsDisplayed()
    }

    @Test
    fun aListThatCannotBeReadSaysSoAndTriesAgain() = runComposeUiTest {
        val sync = ScriptedSync(status())
        show(ScriptedCore(ScriptedStudy(cards(1))), sync = sync)
        goTo(Section.DISPOSITIVOS)
        waitForIdle()
        sync.failure = SyncException(SyncErrorCode.FOLDER_NOT_CLAIMED, "x")
        onNodeWithTag("sync-lost").performClick()
        waitForIdle()
        onNodeWithTag("lost-empty").assertIsDisplayed()
        sync.failure = null
        sync.lostNow = LostList(NOW, listOf(lostVersion("Genética", HistoryKind.TOPIC)))
        onNodeWithTag("lost-retry").performClick()
        waitForIdle()
        onNodeWithText("Genética").assertIsDisplayed()
    }

    @Test
    fun theBackButtonLeavesTheListAndSomethingThatChangedNothingIsToldSo() = runComposeUiTest {
        val sync = ScriptedSync(status())
        sync.lostNow = LostList(NOW, listOf(lostVersion("Genética", HistoryKind.TOPIC, changed = emptyList())))
        open(sync)
        onNodeWithText("Igual ao que vale agora, exceto por quando foi escrita").assertIsDisplayed()
        onNodeWithTag("lost-back").performClick()
        waitForIdle()
        onNodeWithTag("sync-lost").assertIsDisplayed()
    }
}
