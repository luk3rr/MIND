/*
 * Filename: UpdateScreensTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.UpdateNotices
import kotlin.test.Test
import kotlin.test.assertEquals

private const val FIRST_MS = 1_000L
private const val INTERVAL_MS = 5_000L
private const val AFTER_FIRST_CHECK_MS = 1_500L

private val installed = UpdateNotices(automatic = true, firstCheckMs = FIRST_MS, intervalMs = INTERVAL_MS)

@OptIn(ExperimentalTestApi::class)
class UpdateScreensTest {
    private fun core(updates: ScriptedUpdates, readOnly: Boolean = false) =
        ScriptedCore(ScriptedStudy(cards(1)), updates = updates, readOnly = readOnly)

    private fun ComposeUiTest.tap(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    /** The buttons of the notice, which is above the screen that scrolls. */
    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.settings() {
        goTo(Section.CONFIGURACOES)
        waitForIdle()
    }

    private fun ComposeUiTest.wait(ms: Long) {
        mainClock.advanceTimeBy(ms)
        waitForIdle()
    }

    @Test
    fun anInstalledAppAnnouncesANewVersionAndOpensItsPage() = runComposeUiTest {
        val updates = ScriptedUpdates().apply { published = NEWER }
        show(core(updates), updates = installed)
        onNodeWithTag("update-banner").assertDoesNotExist()

        wait(AFTER_FIRST_CHECK_MS)
        onNodeWithText("Nova versão 1.2.0 disponível (você usa a 1.0.0).").assertIsDisplayed()
        wait(INTERVAL_MS)
        assertEquals(listOf("check false", "check false"), updates.calls)

        press("update-open")
        updates.openRefusal = "Não foi possível abrir a página da nova versão."
        press("update-open")
        onNodeWithText("Não foi possível abrir a página da nova versão.").assertIsDisplayed()
        press("update-later")
        onNodeWithTag("update-banner").assertDoesNotExist()
        assertEquals("dismiss 1.2.0", updates.calls.last())
    }

    @Test
    fun withoutAutomaticChecksThePersonAsks() = runComposeUiTest {
        val updates = ScriptedUpdates()
        show(core(updates), updates = UpdateNotices(automatic = false, firstCheckMs = FIRST_MS))
        wait(AFTER_FIRST_CHECK_MS)
        assertEquals(emptyList(), updates.calls)
        settings()
        onNodeWithTag("update-current").performScrollTo().assertTextContains("1.0.0", substring = true)

        tap("update-check")
        onNodeWithTag("update-message").assertTextContains("Você está na versão mais recente.")
        updates.offline = true
        tap("update-check")
        onNodeWithTag("update-message").assertTextContains("Não foi possível verificar", substring = true)
        updates.offline = false
        updates.published = NEWER
        tap("update-check")
        onNodeWithTag("update-message").assertTextContains("Há uma nova versão: 1.2.0.")

        tap("update-enabled")
        assertEquals("enabled false", updates.calls.last())
    }

    @Test
    fun aFolderThatCannotBeWrittenStillHidesTheNotice() = runComposeUiTest {
        val updates = ScriptedUpdates().apply {
            published = NEWER
            refusal = "Esta pasta é só leitura."
        }
        show(core(updates, readOnly = true), updates = installed)
        wait(AFTER_FIRST_CHECK_MS)
        press("update-later")
        onNodeWithTag("update-banner").assertDoesNotExist()
        settings()
        onNodeWithTag("update-enabled").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun aPlatformWithoutNoticesShowsNeitherTheBannerNorTheSetting() = runComposeUiTest {
        val updates = ScriptedUpdates().apply { published = NEWER }
        show(core(updates))
        settings()
        onNodeWithText("Atualizações").assertDoesNotExist()
        assertEquals(emptyList(), updates.calls)
    }
}
