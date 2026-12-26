/*
 * Filename: LiveRefreshTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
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

    private val review = ScriptedReview(
        items = mutableListOf(reviewItem(7, "Pergunta 7", "Resposta 7", status = "approved")),
    )

    private fun androidx.compose.ui.test.ComposeUiTest.openEditor(sync: ScriptedSync) {
        show(ScriptedCore(ScriptedStudy(cards(7)), review = review), sync = sync)
        onNodeWithTag("study-now").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("reveal").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("item-edit").performScrollTo().performClick()
        waitForIdle()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.changeElsewhere(sync: ScriptedSync) {
        review.items[0] = review.items[0].copy(front = "Pergunta de outro aparelho")
        runBlocking { sync.changes.emit(change(workspaceId = 1)) }
        waitForIdle()
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
    }

    @Test
    fun anOpenEditorWithADraftKeepsItAndSaysTheItemChangedElsewhere() = runComposeUiTest {
        val sync = ScriptedSync(status())
        openEditor(sync)
        onNodeWithTag("edit-front").performTextReplacement("Meu rascunho")

        changeElsewhere(sync)

        onNodeWithTag("edit-elsewhere").assertIsDisplayed()
        onNodeWithTag("edit-front").assertTextContains("Meu rascunho")
        onNodeWithTag("edit-elsewhere-see").performClick()
        waitForIdle()
        onNodeWithTag("edit-front").assertTextContains("Meu rascunho")
        onNodeWithTag("edit-elsewhere-confirm").performClick()
        waitForIdle()
        onNodeWithTag("edit-front").assertTextContains("Pergunta de outro aparelho")
        onNodeWithTag("edit-elsewhere").assertDoesNotExist()
    }

    @Test
    fun escClosesTheQuestionAboutAnItemChangedElsewhereBeforeTheEditor() = runComposeUiTest {
        val sync = ScriptedSync(status())
        openEditor(sync)
        onNodeWithTag("edit-front").performTextReplacement("Meu rascunho")
        changeElsewhere(sync)
        onNodeWithTag("edit-elsewhere-see").performClick()
        waitForIdle()
        escCloses("edit-elsewhere-confirm")
        onNodeWithTag("edit-front").assertTextContains("Meu rascunho")
    }

    @Test
    fun keepingMineDismissesTheNoticeAndLeavesTheDraft() = runComposeUiTest {
        val sync = ScriptedSync(status())
        openEditor(sync)
        onNodeWithTag("edit-front").performTextReplacement("Meu rascunho")
        changeElsewhere(sync)

        onNodeWithTag("edit-elsewhere-keep").performClick()
        waitForIdle()

        onNodeWithTag("edit-elsewhere").assertDoesNotExist()
        onNodeWithTag("edit-front").assertTextContains("Meu rascunho")
    }

    @Test
    fun withNothingTypedTheNewVersionJustAppears() = runComposeUiTest {
        val sync = ScriptedSync(status())
        openEditor(sync)

        changeElsewhere(sync)

        onNodeWithTag("edit-elsewhere").assertDoesNotExist()
        onNodeWithTag("edit-front").assertTextContains("Pergunta de outro aparelho")
    }
}
