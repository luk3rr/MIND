/*
 * Filename: NotebookAndTopicsScreensTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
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
        onNodeWithText("Caderno").assertIsDisplayed()
    }

    @Test
    fun theNotebookListsTheMistakesAndFiltersByTopic() = runComposeUiTest {
        show(core())
        onNodeWithText("Caderno").performClick()
        waitForIdle()
        onNodeWithTag("caderno-counts").assertIsDisplayed()
        onNodeWithText("Card do erro 1").assertIsDisplayed()
        onNodeWithText("Card do erro 2").assertIsDisplayed()
        onNodeWithTag("topic-2").performClick()
        waitForIdle()
        onNodeWithText("Card do erro 2").assertIsDisplayed()
        onNodeWithTag("topic-all").performClick()
        waitForIdle()
        onNodeWithText("Card do erro 1").assertIsDisplayed()
    }

    @Test
    fun anEmptyNotebookSaysThereIsNoMistake() = runComposeUiTest {
        show(core(notebook = ScriptedNotebook(empty = true)))
        onNodeWithText("Caderno").performClick()
        waitForIdle()
        onNodeWithTag("caderno-empty").assertIsDisplayed()
    }

    @Test
    fun redoingTheMissedQuestionsOpensThePracticeWithRedoOn() = runComposeUiTest {
        show(core(ScriptedPractice(listOf(1, 2)).also { it.retry = 2 }))
        onNodeWithText("Caderno").performClick()
        waitForIdle()
        onNodeWithTag("redo-questions").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("redo").assertIsOn()
    }

    @Test
    fun studyingTheCardsOfTheNotebookOpensTheStudySection() = runComposeUiTest {
        show(core())
        onNodeWithText("Caderno").performClick()
        waitForIdle()
        onNodeWithTag("study-notebook").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("study-screen").assertIsDisplayed()
    }

    @Test
    fun aWrongAnswerCanBecomeACardOnce() = runComposeUiTest {
        val notebook = ScriptedNotebook()
        show(core(notebook = notebook))
        onNodeWithText("Praticar").performClick()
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
        onNodeWithText("Estatísticas").performClick()
        waitForIdle()
        onNodeWithTag("rename-3").performScrollTo().performClick()
        onNodeWithTag("topic-name").performTextReplacement("Química orgânica")
        onNodeWithTag("topic-confirm").performClick()
        waitForIdle()
        assertEquals("Química orgânica", topics.topics.last().name)
        onNodeWithTag("merge-3").performScrollTo().performClick()
        onNodeWithTag("target-1").performClick()
        onNodeWithTag("topic-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("Biologia", "Física"), topics.topics.map { it.name })
        onNodeWithTag("delete-2").performScrollTo().performClick()
        onNodeWithText("Os itens ficam sem tópico. Essa ação não pode ser desfeita.").assertIsDisplayed()
        onNodeWithTag("topic-confirm").performClick()
        waitForIdle()
        assertEquals(listOf("Biologia"), topics.topics.map { it.name })
    }

    @Test
    fun aNameInUseExplainsThatMergingIsTheWay() = runComposeUiTest {
        show(core())
        onNodeWithText("Estatísticas").performClick()
        waitForIdle()
        onNodeWithTag("rename-1").performScrollTo().performClick()
        onNodeWithTag("topic-name").performTextReplacement("física")
        onNodeWithTag("topic-confirm").performClick()
        waitForIdle()
        onNodeWithTag("topic-error").assertIsDisplayed()
    }

    @Test
    fun aReadOnlyFolderCannotChangeTopics() = runComposeUiTest {
        show(core(readOnly = true))
        onNodeWithText("Estatísticas").performClick()
        waitForIdle()
        onNodeWithTag("rename-1").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("delete-1").assertIsNotEnabled()
    }

    @Test
    fun aWorkspaceWithoutTopicsSaysSo() = runComposeUiTest {
        show(core(topics = ScriptedTopics()))
        onNodeWithText("Estatísticas").performClick()
        waitForIdle()
        onNodeWithTag("topics-empty").performScrollTo().assertIsDisplayed()
        onNodeWithTag("merge-1").assertDoesNotExist()
        onNodeWithText("Tópicos").assertIsDisplayed()
    }
}
