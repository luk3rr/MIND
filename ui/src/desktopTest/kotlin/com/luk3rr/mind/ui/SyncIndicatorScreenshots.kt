/*
 * Filename: SyncIndicatorScreenshots.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.sync.Direction
import com.luk3rr.mind.core.sync.ExchangeItems
import com.luk3rr.mind.core.sync.HistoryEntry
import com.luk3rr.mind.core.sync.HistoryKind
import com.luk3rr.mind.core.sync.HistoryResult
import com.luk3rr.mind.core.sync.KindSummary
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.core.sync.SyncHistory
import com.luk3rr.mind.ui.app.STATUS_BAR_TAG
import com.luk3rr.mind.ui.app.SYNC_INDICATOR_TAG
import com.luk3rr.mind.ui.app.Section
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * Pictures of the icon of synchronization and its panel. They are written only when the environment variable
 * `MIND_SCREENSHOTS` names a folder; a normal test run does nothing here.
 */
@OptIn(ExperimentalTestApi::class)
class SyncIndicatorScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun ComposeUiTest.save(name: String, image: androidx.compose.ui.graphics.ImageBitmap) {
        val target = folder ?: return
        target.mkdirs()
        ImageIO.write(image.toAwtImage(), "png", File(target, "$name.png"))
    }

    private fun ComposeUiTest.shoot(theme: String) {
        save("sync-bar-$theme", onNodeWithTag(STATUS_BAR_TAG).captureToImage())
        onNodeWithTag(SYNC_INDICATOR_TAG).performClick()
        waitForIdle()
        save("sync-panel-$theme", onAllNodes(isRoot()).onLast().captureToImage())
        save("sync-window-$theme", onAllNodes(isRoot()).onFirst().captureToImage())
    }

    private fun scripted() = ScriptedSync(status()).apply {
        past = SyncHistory(
            NOW,
            listOf(Direction.RECEIVED, Direction.SENT).map {
                HistoryEntry(
                    it.name,
                    NOW,
                    "tablet",
                    "Tablet-Lucas",
                    it,
                    HistoryResult.DONE,
                    items = ExchangeItems(listOf(KindSummary(HistoryKind.CARD, 3), KindSummary(HistoryKind.TASK, 1))),
                )
            },
        )
    }

    @Test
    fun dark() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))), sync = scripted())
        waitForIdle()
        shoot("dark")
    }

    @Test
    fun theNarrowestBar() = runComposeUiTest {
        show(
            ScriptedCore(ScriptedStudy(cards(1))),
            width = 840,
            sync = scripted().apply {
                flow.value = status().copy(live = LiveState.FAILING)
            },
        )
        waitForIdle()
        save("sync-bar-840", onNodeWithTag(STATUS_BAR_TAG).captureToImage())
    }

    private fun ComposeUiTest.atSize(size: String) {
        show(ScriptedCore(ScriptedStudy(cards(1))), sync = scripted())
        waitForIdle()
        goTo(Section.CONFIGURACOES)
        onNodeWithTag("text-size-$size").performScrollTo().performClick()
        waitForIdle()
        shoot(size.lowercase())
    }

    @Test
    fun largeText() = runComposeUiTest { atSize("LARGE") }

    @Test
    fun compactText() = runComposeUiTest { atSize("COMPACT") }

    @Test
    fun light() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(1))), sync = scripted())
        waitForIdle()
        onNodeWithTag("bar-theme").performClick()
        waitForIdle()
        shoot("light")
    }
}
