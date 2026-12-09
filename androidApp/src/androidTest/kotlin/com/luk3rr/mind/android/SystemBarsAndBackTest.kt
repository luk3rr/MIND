/*
 * Filename: SystemBarsAndBackTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val WAIT_MS = 15_000L

/**
 * The app stays clear of the bars of the system, gives them icons that read on its theme, and the back button steps
 * back through the app before it lets the system close it.
 */
class SystemBarsAndBackTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) = rule.waitUntil(WAIT_MS) {
        rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForText(text: String) = rule.waitUntil(WAIT_MS) {
        rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    /** A new data folder with one workspace, open on Today. */
    private fun openWorkspace() {
        rule.onNodeWithText("Abrir").performClick()
        waitFor("folder-start")
        rule.onNodeWithTag("folder-start").performClick()
        waitFor("workspace-new")
        rule.onNodeWithTag("workspace-new").performClick()
        waitFor("workspace-name")
        rule.onNodeWithTag("workspace-name").performTextInput("Biologia")
        rule.onNodeWithText("Criar").performClick()
        waitFor("open-1")
        rule.onNodeWithTag("open-1").performClick()
        waitFor("bar-theme")
    }

    private fun pressBack() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun title(): String =
        rule.onNodeWithTag(SCREEN_TITLE_TAG).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()

    /** Whether the app takes the back button; when it does not, the system closes (or hides) the app. */
    private fun appTakesBack(): Boolean = rule.runOnUiThread {
        rule.activity.onBackPressedDispatcher.hasEnabledCallbacks()
    }

    @Test
    fun theContentStaysClearOfTheStatusBarAndOfTheNavigationBar() {
        openWorkspace()
        val bars = rule.runOnUiThread {
            ViewCompat.getRootWindowInsets(rule.activity.window.decorView)!!
                .getInsets(WindowInsetsCompat.Type.systemBars())
        }
        val height = rule.activity.window.decorView.height
        assertTrue("the device has a status bar", bars.top > 0)
        val menu = rule.onNodeWithText("MIND").fetchSemanticsNode().boundsInRoot
        assertTrue("the menu starts under the status bar", menu.top >= bars.top)
        val footer = rule.onNodeWithTag("bar-theme").fetchSemanticsNode().boundsInRoot
        assertTrue("the status bar of the app ends above the navigation bar", footer.bottom <= height - bars.bottom)
    }

    @Test
    fun theIconsOfTheBarsFollowTheThemeOfTheApp() {
        openWorkspace()
        val controller = { WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView) }
        rule.waitForIdle()
        // The app opens in the dark theme: light icons.
        assertFalse(rule.runOnUiThread { controller().isAppearanceLightStatusBars })
        assertFalse(rule.runOnUiThread { controller().isAppearanceLightNavigationBars })
        rule.onNodeWithTag("bar-theme").performClick()
        rule.waitForIdle()
        assertTrue(rule.runOnUiThread { controller().isAppearanceLightStatusBars })
        assertTrue(rule.runOnUiThread { controller().isAppearanceLightNavigationBars })
    }

    @Test
    fun backWalksTheSectionsThenTheWorkspacesAndOnlyThenLeavesTheButtonToTheSystem() {
        openWorkspace()
        rule.onNodeWithTag("menu-BIBLIOTECA").performClick()
        rule.onNodeWithTag("menu-CONFIGURACOES").performClick()
        rule.waitForIdle()
        assertEquals("Configurações", title())
        assertTrue(appTakesBack())

        pressBack()
        assertEquals("Biblioteca", title())
        pressBack()
        assertEquals("Hoje", title())
        pressBack()
        waitFor("workspace-new")
        assertFalse(appTakesBack())

        // The devices open over the list close first; on the list itself the system takes the button.
        rule.onNodeWithTag("open-devices").performClick()
        waitForText("‹ Workspaces")
        assertTrue(appTakesBack())
        pressBack()
        waitFor("workspace-new")
        assertFalse(appTakesBack())
    }
}
