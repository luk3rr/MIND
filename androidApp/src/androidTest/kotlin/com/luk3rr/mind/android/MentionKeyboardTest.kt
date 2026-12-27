/*
 * Filename: MentionKeyboardTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.graphics.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val WAIT_MS = 15_000L

/** The list an `@` opens stays clear of the on-screen keyboard. */
class MentionKeyboardTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) = rule.waitUntil(WAIT_MS) {
        rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(tag: String) {
        waitFor(tag)
        rule.onNodeWithTag(tag).performClick()
    }

    /** A new data folder, a workspace and a subject, with the dialog of a new task open. */
    private fun openNewTask() {
        rule.onNodeWithText("Abrir").performClick()
        tap("folder-start")
        tap("workspace-new")
        waitFor("workspace-name")
        rule.onNodeWithTag("workspace-name").performTextInput("Biologia")
        rule.onNodeWithText("Criar").performClick()
        tap("open-1")
        tap("menu-PLANO")
        tap("plan-first-subject")
        waitFor("subject-title")
        rule.onNodeWithTag("subject-title").performTextInput("Algebra")
        tap("subject-add")
        tap("queue-close")
        rule.onNodeWithText("Tarefas").performClick()
        tap("tasks-new")
    }

    private fun keyboardHeight(): Int = rule.runOnUiThread {
        ViewCompat.getRootWindowInsets(rule.activity.window.decorView)
            ?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
    }

    /** The part of the screen over the keyboard, as the window of the app sees it. */
    private fun freeArea(): Rect = rule.runOnUiThread {
        Rect().also { rule.activity.window.decorView.getWindowVisibleDisplayFrame(it) }
    }

    private fun SemanticsNodeInteraction.onScreen(): Pair<Float, Float> {
        val node = fetchSemanticsNode()
        return node.positionOnScreen.y to node.positionOnScreen.y + node.size.height
    }

    @Test
    fun theListOfMentionsStaysOverTheKeyboard() {
        openNewTask()
        waitFor("task-description")
        // Enough lines to take the cursor close to where the keyboard comes.
        rule.onNodeWithTag("task-description").performClick()
        rule.onNodeWithTag("task-description").performTextInput("linha\n".repeat(8) + "@")
        waitFor("mention-list")
        rule.waitUntil(WAIT_MS) { keyboardHeight() > 0 }
        rule.waitForIdle()

        val free = freeArea()
        val (top, bottom) = rule.onNodeWithTag("mention-list").onScreen()
        assertTrue("the list starts at $top, over the screen", top >= free.top)
        assertTrue("the list ends at $bottom, behind the keyboard at ${free.bottom}", bottom <= free.bottom)
    }
}
