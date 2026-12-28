/*
 * Filename: MentionScreensTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.mentions.Mention
import com.luk3rr.mind.core.mentions.MentionIndex
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionRef
import com.luk3rr.mind.core.mentions.MentionSyntax
import com.luk3rr.mind.core.mentions.MentionTarget
import com.luk3rr.mind.core.mentions.MentionsApi
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private val OTHER_CARD = MentionRef(MentionKind.CARD, "t1")
private val DELETED_CARD = MentionRef(MentionKind.CARD, "gone")
private val BOOK = MentionRef(MentionKind.BOOK, "b1")

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour, and the steps they share
class MentionScreensTest {
    private val reader = ScriptedReader(pages = 3).apply { lastPage = 1 }
    private val mentions = object : MentionsApi {
        override suspend fun index() = Result.Ok(
            MentionIndex(
                listOf(
                    MentionTarget(MentionKind.CARD, "t1", "Crase e regência", "Álgebra"),
                    MentionTarget(MentionKind.BOOK, "b1", "Gramática", "Acervo", pages = 300),
                    MentionTarget(MentionKind.SUBJECT, "s0", "Álgebra", "Plano"),
                    MentionTarget(MentionKind.SUBJECT, "s1", "Biologia", "Plano"),
                    MentionTarget(
                        MentionKind.MATERIAL,
                        "m1",
                        "Guia",
                        "Biologia",
                        workspaceUid = "w",
                        workspaceId = 1,
                        materialId = 1,
                        materialKind = "md",
                    ),
                    MentionTarget(
                        MentionKind.MATERIAL,
                        "m2",
                        "Atlas",
                        "Biologia",
                        workspaceUid = "w",
                        workspaceId = 1,
                        materialId = 1,
                        materialKind = "pdf",
                        pages = 3,
                    ),
                ),
            ),
        )
    }

    private fun ComposeUiTest.open(description: String): ScriptedPlanning {
        val planning = ScriptedPlanning("Álgebra" to null, "Biologia" to null)
        runBlocking {
            planning.createTask(TaskDraft("s0", "s0-l0", "um", description = description))
            planning.createTask(TaskDraft("s0", "s0-l0", "dois"))
        }
        val core = ScriptedCore(
            ScriptedStudy(cards(1)),
            planning = planning,
            mentions = mentions,
            library = library(),
            reader = reader,
        )
        show(core, width = 1100)
        goTo(Section.PLANO)
        waitForIdle()
        press("band-s0")
        press("task-t0")
        return planning
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.asText() {
        onNodeWithTag("task-description-mode-raw").performScrollTo()
        press("task-description-mode-raw")
        onNodeWithTag("task-description").performScrollTo()
        press("task-description")
    }

    private fun ComposeUiTest.saved(planning: ScriptedPlanning): String {
        onNodeWithTag("task-save").performClick()
        waitForIdle()
        return checkNotNull(planning.saved).description
    }

    @Test
    fun typingAnAtListsWhatCanBeMentionedAndEnterWritesIt() = runComposeUiTest {
        val planning = open("")
        onNodeWithTag("task-description").performScrollTo().performTextInput("ler @cra")
        waitForIdle()
        onNode(hasText("Crase e regência") and hasAnyAncestor(hasTestTag("mention-list")), true).assertExists()
        onNodeWithTag("task-description").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()

        onNodeWithTag("mention-list").assertDoesNotExist()
        onNode(hasText("ler @Crase e regência", substring = true), true).assertExists()
        assertEquals("ler ${MentionSyntax.markdown(Mention(OTHER_CARD, "Crase e regência"))} ", saved(planning))
    }

    @Test
    fun aPageTypedAfterTheNameIsWrittenWithTheMention() = runComposeUiTest {
        val planning = open("")
        onNodeWithTag("task-description").performScrollTo().performTextInput("@gram:999")
        waitForIdle()
        // Beyond the last page is the last page, and the row says which will be written.
        onNode(hasText("p. 300") and hasAnyAncestor(hasTestTag("mention-list")), true).assertExists()
        onNodeWithTag("task-description").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()

        onNode(hasText("@Gramática · p. 300", substring = true), true).assertExists()
        assertEquals("${MentionSyntax.markdown(Mention(BOOK, "Gramática", 300))} ", saved(planning))
    }

    @Test
    fun thePageOfAMentionIsSetFromItsMenu() = runComposeUiTest {
        val planning = open(MentionSyntax.markdown(Mention(BOOK, "Gramática")))
        val rendered = hasText("@Gramática", substring = true) and
            hasAnyAncestor(hasTestTag("task-description-rendered"))
        onNode(rendered, true).performTouchInput { click(centerLeft + percentOffset(0.02f, 0f)) }
        waitForIdle()
        press("mention-page")
        onNodeWithTag("mention-page-field").performTextInput("42")
        press("mention-page-confirm")

        onNode(hasText("@Gramática · p. 42", substring = true), true).assertExists()
        assertEquals(MentionSyntax.markdown(Mention(BOOK, "Gramática", 42)), saved(planning))
    }

    @Test
    fun escClosesOnlyTheList() = runComposeUiTest {
        open("")
        onNodeWithTag("task-description").performScrollTo().performTextInput("@cra")
        waitForIdle()
        // The list is gone by the time the key is released, and the release must not close the card either.
        onNodeWithTag("task-description").performKeyInput { keyDown(Key.Escape) }
        waitForIdle()
        onNodeWithTag("task-description").performKeyInput { keyUp(Key.Escape) }
        waitForIdle()

        onNodeWithTag("mention-list").assertDoesNotExist()
        onNodeWithTag("task-dialog").assertExists()
    }

    @Test
    fun aBackspaceTakesAWholeMention() = runComposeUiTest {
        val planning = open("")
        onNodeWithTag("task-description").performScrollTo().performTextInput("a @cra")
        waitForIdle()
        press("mention-option-0")
        onNodeWithTag("task-description").performKeyInput {
            pressKey(Key.Backspace)
            pressKey(Key.Backspace)
        }
        waitForIdle()

        assertEquals("a ", saved(planning))
    }

    @Test
    fun aMentionOfSomethingDeletedOffersToBeRemoved() = runComposeUiTest {
        val planning = open(MentionSyntax.markdown(Mention(DELETED_CARD, "Antigo")) + " fim")
        val rendered = hasText("@Antigo", substring = true) and
            hasAnyAncestor(hasTestTag("task-description-rendered"))
        onNode(rendered, true).performTouchInput { click(centerLeft + percentOffset(0.02f, 0f)) }
        waitForIdle()
        onNodeWithTag("mention-open").assertDoesNotExist()
        press("mention-remove")

        assertEquals("fim", saved(planning))
    }

    @Test
    fun openingACardKeepsTheOneBeingWrittenForLater() = runComposeUiTest {
        open(MentionSyntax.markdown(Mention(OTHER_CARD, "velho nome")) + " fim")
        val rendered = hasText("@Crase e regência", substring = true) and
            hasAnyAncestor(hasTestTag("task-description-rendered"))
        onNode(rendered, true).performTouchInput { click(centerLeft + percentOffset(0.02f, 0f)) }
        waitForIdle()
        press("mention-open")
        onNode(hasText("dois") and hasAnyAncestor(hasTestTag("task-window")), true).assertExists()

        press("task-cancel")
        onNode(hasText("um") and hasAnyAncestor(hasTestTag("task-window")), true).assertExists()
    }

    private fun ComposeUiTest.openMention(name: String) {
        val rendered = hasText("@$name", substring = true) and
            hasAnyAncestor(hasTestTag("task-description-rendered"))
        onNode(rendered, true).performTouchInput { click(centerLeft + percentOffset(0.02f, 0f)) }
        waitForIdle()
        press("mention-open")
    }

    private fun ComposeUiTest.assertCardBack() {
        onNode(hasText("um") and hasAnyAncestor(hasTestTag("task-window")), true).assertExists()
    }

    @Test
    fun openingAMentionWithAPageShowsThatPageAndKeepsWhereThePersonStopped() = runComposeUiTest {
        open(MentionSyntax.markdown(Mention(MentionRef(MentionKind.MATERIAL, "m2", "w"), "Atlas", 2)))
        openMention("Atlas · p. 2")
        mainClock.advanceTimeBy(2_000)
        waitForIdle()

        onNodeWithTag("reader-position").assertTextContains("Página 2 de 3")
        assertEquals(emptyList(), reader.saved.toList())
    }

    @Test
    fun openingASubjectShowsItsBoardAndLeavingItBringsTheCardBack() = runComposeUiTest {
        open(MentionSyntax.markdown(Mention(MentionRef(MentionKind.SUBJECT, "s1"), "Biologia")))
        openMention("Biologia")
        onNodeWithTag("task-window").assertDoesNotExist()

        goTo(Section.HOJE)
        goTo(Section.PLANO)
        waitForIdle()
        assertCardBack()
    }

    @Test
    fun openingAMaterialLeavesThePlanAndTheCardWaits() = runComposeUiTest {
        open(MentionSyntax.markdown(Mention(MentionRef(MentionKind.MATERIAL, "m1", "w"), "Guia")))
        openMention("Guia")
        onNodeWithTag("task-window").assertDoesNotExist()

        goTo(Section.PLANO)
        waitForIdle()
        assertCardBack()
    }
}
