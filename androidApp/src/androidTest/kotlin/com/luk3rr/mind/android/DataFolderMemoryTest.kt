/*
 * Filename: DataFolderMemoryTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

private const val WAIT_MS = 15_000L

/** The data folder chosen once is opened again by itself the next time the app opens. */
class DataFolderMemoryTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitForWorkspaces() = rule.waitUntil(WAIT_MS) {
        rule.onAllNodes(hasTestTag("workspace-new")).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun theChosenFolderOpensAgainWhenTheAppIsOpenedAgain() {
        rule.onNodeWithText("Abrir").performClick()
        rule.waitUntil(WAIT_MS) { rule.onAllNodes(hasTestTag("folder-start")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("folder-start").performClick()
        waitForWorkspaces()

        // The activity is made again, as when the person closes the app and opens it later.
        rule.activityRule.scenario.recreate()

        waitForWorkspaces()
        rule.onAllNodes(hasText("Pasta de dados")).fetchSemanticsNodes().let { check(it.isEmpty()) { "asked again" } }
    }
}
