/*
 * Filename: EmptyFolderScreensTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.MindApp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class EmptyFolderScreensTest {
    private val folder = ScriptedDataFolder(empty = true)
    private val core = ScriptedCore(ScriptedStudy(cards(1)), dataFolder = folder)

    private fun ComposeUiTest.openFolder() {
        setContent { MindApp({ core }, "/data", { NOW }, { 0 }) }
        onNodeWithTag("folder-start").assertDoesNotExist()
        onNodeWithText("Abrir").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.start() {
        onNodeWithTag("folder-start").performClick()
        waitForIdle()
    }

    @Test
    fun anEmptyFolderOffersToStartFromZeroAndThenOpens() = runComposeUiTest {
        openFolder()
        onNodeWithTag("folder-empty").assertIsDisplayed()
        assertEquals(0, folder.started)

        start()
        assertEquals(1, folder.started)
        onNodeWithTag("folder-empty").assertDoesNotExist()
        onNodeWithText("Workspaces").assertIsDisplayed()
    }

    @Test
    fun theOfferBelongsToTheFolderThatWasOpened() = runComposeUiTest {
        openFolder()

        onNodeWithTag("welcome-folder").performClick()
        waitForIdle()
        onNode(hasSetTextAction()).performTextReplacement("/other")
        waitForIdle()
        onNodeWithTag("folder-start").assertDoesNotExist()
    }

    @Test
    fun aFolderThatCannotBePreparedSaysWhy() = runComposeUiTest {
        folder.refusal = "Não foi possível preparar a pasta: sem permissão"
        openFolder()

        start()
        onNodeWithText("Não foi possível preparar a pasta: sem permissão").assertIsDisplayed()
    }
}
