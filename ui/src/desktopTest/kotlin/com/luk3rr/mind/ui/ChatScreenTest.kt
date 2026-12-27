/*
 * Filename: ChatScreenTest.kt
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
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ChatScreenTest {
    private val chat = ScriptedChat()
    private val library = library()

    private fun ComposeUiTest.open(readOnly: Boolean = false) {
        show(ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, library = library, chat = chat))
        goTo(Section.CHAT)
        waitForIdle()
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.ask(question: String) {
        onNodeWithTag("chat-question").performTextReplacement(question)
        click("chat-ask")
    }

    @Test
    fun aQuestionIsAnsweredWithItsSourcesAndTheNewestComesFirst() = runComposeUiTest {
        chat.history += reply(1, "Pergunta antiga", supported = false)
        open()
        onNodeWithText("Sem suporte no material", substring = true).assertIsDisplayed()
        ask("O que a membrana faz?")
        assertEquals(listOf("O que a membrana faz?"), chat.asked)
        onNodeWithText("A membrana controla a passagem.").assertIsDisplayed()
        onNodeWithTag("chat-ask").assertIsNotEnabled()
        val first = onNodeWithTag("chat-message-2").fetchSemanticsNode().boundsInRoot.top
        val second = onNodeWithTag("chat-message-1").fetchSemanticsNode().boundsInRoot.top
        assertTrue(first < second)
    }

    @Test
    fun aSourceOpensTheChunksOfItsMaterial() = runComposeUiTest {
        chat.history += reply(1, "O que a membrana faz?")
        open()
        click("chat-source-1-0")
        onNodeWithText("Texto do trecho 3", substring = true).assertExists()
    }

    @Test
    fun aRefusalIsShownAndTheQuestionStays() = runComposeUiTest {
        chat.refusal = "Aceite o envio de trechos ao provedor."
        open()
        ask("O que é osmose?")
        onNodeWithTag("chat-error").assertTextContains("Aceite o envio", substring = true)
        onNodeWithTag("chat-question").assertTextContains("O que é osmose?")
        click("setup-fix")
        onNodeWithTag("setup-step").assertExists()
    }

    @Test
    fun theHistoryIsClearedOnlyAfterAConfirmation() = runComposeUiTest {
        chat.history += reply(1, "Pergunta antiga")
        open()
        click("chat-clear")
        assertEquals(1, chat.history.size)
        onNodeWithTag("chat-clear-confirm").performClick()
        waitForIdle()
        onNodeWithTag("chat-empty").assertIsDisplayed()
        assertTrue(chat.history.isEmpty())
    }

    @Test
    fun escClosesTheQuestionAboutTheHistory() = runComposeUiTest {
        chat.history += reply(1, "Pergunta antiga")
        open()
        click("chat-clear")
        escCloses("chat-clear-confirm")
        assertEquals(1, chat.history.size)
    }

    @Test
    fun aFolderThatIsOnlyReadDoesNotAsk() = runComposeUiTest {
        open(readOnly = true)
        onNodeWithTag("chat-question").performTextReplacement("O que é osmose?")
        waitForIdle()
        onNodeWithTag("chat-ask").assertIsNotEnabled()
    }
}
