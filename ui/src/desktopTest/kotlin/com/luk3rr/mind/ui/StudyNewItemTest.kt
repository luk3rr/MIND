/*
 * Filename: StudyNewItemTest.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test

/** Writing a new item from the tabs of Estudar. */
@OptIn(ExperimentalTestApi::class)
class StudyNewItemTest {
    private fun ComposeUiTest.openForm(section: Section) {
        show(ScriptedCore(ScriptedStudy(cards(2))))
        goTo(section)
        waitForIdle()
        onNodeWithTag("novo-open").performClick()
        waitForIdle()
    }

    @Test
    fun theCardsTabOpensTheFormOnACard() = runComposeUiTest {
        openForm(Section.ESTUDAR)
        onNodeWithTag("novo-front").assertExists()
    }

    @Test
    fun theQuestionsTabOpensTheFormOnAQuestion() = runComposeUiTest {
        openForm(Section.PRATICAR)
        onNodeWithTag("novo-statement").assertExists()
    }

    @Test
    fun theErrorNotebookOpensTheForm() = runComposeUiTest {
        openForm(Section.CADERNO)
        onNodeWithTag("novo-front").assertExists()
    }

    @Test
    fun aFolderThatIsOnlyReadHasNoWayToWrite() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(cards(2)), readOnly = true))
        goTo(Section.ESTUDAR)
        waitForIdle()
        onNodeWithTag("novo-open").assertDoesNotExist()
    }
}
