/*
 * Filename: NotebookAndTopicsScreensTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class NotebookAndTopicsScreensTest {
    private fun core(
        practice: ScriptedPractice = ScriptedPractice(listOf(1, 2)),
        notebook: ScriptedNotebook = ScriptedNotebook(),
        topics: ScriptedTopics = ScriptedTopics("Biologia", "Física", "Química"),
        readOnly: Boolean = false,
    ) = ScriptedCore(
        ScriptedStudy(cards(1)),
        readOnly = readOnly,
        practice = practice,
        notebook = notebook,
        topics = topics,
    )

    @Test
    fun theMenuHasTheNotebookSection() = runComposeUiTest {
        show(core())
        goTo(Section.CADERNO)
        waitForIdle()
        onNodeWithTag("tab-CADERNO").assertIsSelected()
    }

    @Test
    fun theNotebookListsTheMistakesAndFiltersByTopic() = runComposeUiTest {
        show(core())
        goTo(Section.CADERNO)
        waitForIdle()
        onNodeWithTag("caderno-counts").assertIsDisplayed()
        onNodeWithText("Card do erro 1").assertIsDisplayed()
        onNodeWithText("Card do erro 2").assertIsDisplayed()
        chooseFromMenu("caderno-topic", "caderno-topic-2")
        onNodeWithText("Card do erro 2").assertIsDisplayed()
        chooseFromMenu("caderno-topic", "caderno-topic-all")
        onNodeWithText("Card do erro 1").assertIsDisplayed()
    }

    @Test
    fun anEmptyNotebookSaysThereIsNoMistake() = runComposeUiTest {
        show(core(notebook = ScriptedNotebook(empty = true)))
        goTo(Section.CADERNO)
        waitForIdle()
        onNodeWithTag("caderno-empty").assertIsDisplayed()
    }

    @Test
    fun redoingTheMissedQuestionsOpensThePracticeWithRedoOn() = runComposeUiTest {
        show(core(ScriptedPractice(listOf(1, 2)).also { it.retry = 2 }))
        goTo(Section.CADERNO)
        waitForIdle()
        onNodeWithTag("redo-questions").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("redo").assertIsOn()
    }

    @Test
    fun studyingTheCardsOfTheNotebookOpensTheStudySection() = runComposeUiTest {
        show(core())
        goTo(Section.CADERNO)
        waitForIdle()
        onNodeWithTag("study-notebook").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("study-screen").assertIsDisplayed()
    }

    @Test
    fun aWrongAnswerCanBecomeACardOnce() = runComposeUiTest {
        val notebook = ScriptedNotebook()
        show(core(notebook = notebook))
        goTo(Section.PRATICAR)
        onNodeWithTag("option-A").performClick()
        onNodeWithTag("answer").performClick()
        waitForIdle()
        onNodeWithTag("make-card").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Card criado. Ele já está na fila de estudo.").assertIsDisplayed()
        onNodeWithTag("make-card").assertIsNotEnabled()
        assertEquals(setOf(1), notebook.made)
    }

    @Test
    fun theTopicsAreRenamedMergedAndDeletedFromTheStatistics() = runComposeUiTest {
        val topics = ScriptedTopics("Biologia", "Física", "Química")
        show(core(topics = topics))
        goTo(Section.ESTATISTICAS)
        waitForIdle()
        chooseFromMenu("more-topic-3", "rename-3")
        onNodeWithTag("topic-name").performTextReplacement("Química orgânica")
        onNodeWithTag("topic-confirm").performClick()
        waitForIdle()
        assertEquals("Química orgânica", topics.topics.last().name)
        chooseFromMenu("more-topic-3", "merge-3")
        onNodeWithTag("topic-target").performClick()
        onNodeWithTag("topic-target-1").performClick()
        onNodeWithTag("topic-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("Biologia", "Física"), topics.topics.map { it.name })
        chooseFromMenu("more-topic-2", "delete-2")
        onNodeWithText("Os itens ficam sem tópico. Essa ação não pode ser desfeita.").assertIsDisplayed()
        onNodeWithTag("topic-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("Biologia"), topics.topics.map { it.name })
    }

    @Test
    fun escClosesEachDialogOfATopic() = runComposeUiTest {
        show(core())
        goTo(Section.ESTATISTICAS)
        waitForIdle()
        for (action in listOf("rename-3", "merge-3", "delete-3")) {
            chooseFromMenu("more-topic-3", action)
            escCloses("topic-confirm")
        }
    }

    @Test
    fun aNameInUseExplainsThatMergingIsTheWay() = runComposeUiTest {
        show(core())
        goTo(Section.ESTATISTICAS)
        waitForIdle()
        chooseFromMenu("more-topic-1", "rename-1")
        onNodeWithTag("topic-name").performTextReplacement("física")
        onNodeWithTag("topic-confirm").performClick()
        waitForIdle()
        onNodeWithTag("topic-error").assertIsDisplayed()
    }

    @Test
    fun aReadOnlyFolderCannotChangeTopics() = runComposeUiTest {
        show(core(readOnly = true))
        goTo(Section.ESTATISTICAS)
        waitForIdle()
        onNodeWithTag("more-topic-1").performScrollTo().performClick()
        onNodeWithTag("rename-1").assertIsNotEnabled()
        onNodeWithTag("delete-1").assertIsNotEnabled()
    }

    @Test
    fun aWorkspaceWithoutTopicsSaysSo() = runComposeUiTest {
        show(core(topics = ScriptedTopics()))
        goTo(Section.ESTATISTICAS)
        waitForIdle()
        onNodeWithTag("topics-empty").performScrollTo().assertIsDisplayed()
        onNodeWithTag("merge-1").assertDoesNotExist()
        onNodeWithText("Tópicos").assertIsDisplayed()
    }

    @Test
    fun aRowOfATableAnswersToTheRightButtonAndToALongTouch() = runComposeUiTest {
        show(core(topics = ScriptedTopics("Biologia", "Física")))
        goTo(Section.ESTATISTICAS)
        waitForIdle()
        onNodeWithTag("topic-1").performScrollTo().performMouseInput { rightClick(centerLeft + Offset(5f, 0f)) }
        waitForIdle()
        onNodeWithTag("rename-1").performClick()
        onNodeWithTag("topic-name").assertExists()
        onNodeWithText("Cancelar").performClick()
        onNodeWithTag("topic-2").performScrollTo().performTouchInput { longClick(centerLeft + Offset(5f, 0f)) }
        waitForIdle()
        onNodeWithTag("delete-2").assertExists()
    }
}
