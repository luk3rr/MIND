/*
 * Filename: TagPickerTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.controls.canonicalTag
import com.luk3rr.mind.ui.controls.suggestTags
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TagPickerTest {
    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.pressInside(tag: String) {
        onNodeWithTag(tag).performScrollTo()
        press(tag)
    }

    private fun ComposeUiTest.type(text: String) {
        onNodeWithTag("task-new-tag").performScrollTo().performTextInput(text)
        waitForIdle()
    }

    private fun ComposeUiTest.key(keys: List<Key>) {
        onNodeWithTag("task-new-tag").performKeyInput { keys.forEach { pressKey(it) } }
        waitForIdle()
    }

    /** A board where a first card already carries the tags "base" and "Prova", and a second one is being written. */
    private fun ComposeUiTest.openWithKnownTags(): ScriptedPlanning {
        val planning = ScriptedPlanning("Álgebra" to null)
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = 1100)
        goTo(Section.PLANO)
        waitForIdle()
        press("band-s0")
        press("board-new-task")
        onNodeWithTag("task-title").performTextInput("primeira")
        type("base")
        key(listOf(Key.Enter))
        type("Prova")
        key(listOf(Key.Enter))
        press("task-save")
        press("board-new-task")
        onNodeWithTag("task-title").performTextInput("segunda")
        return planning
    }

    @Test
    fun aTagOfAnotherCardIsAddedWithOneClick() = runComposeUiTest {
        val planning = openWithKnownTags()
        onNodeWithTag("task-suggest-0").assertTextContains("#base", substring = true)
        pressInside("task-suggest-0")
        press("task-save")
        assertEquals(listOf("base"), planning.saved?.tags)
    }

    @Test
    fun typingSuggestsWithoutCaseAndTheArrowsAndEnterPick() = runComposeUiTest {
        val planning = openWithKnownTags()
        type("PRO")
        onNodeWithTag("task-suggest-0").assertTextContains("#Prova")
        key(listOf(Key.DirectionDown, Key.Enter))
        press("task-save")
        assertEquals(listOf("Prova"), planning.saved?.tags)
    }

    @Test
    fun enterWithoutAChosenSuggestionCreatesTheTypedTagInTheExistingSpelling() = runComposeUiTest {
        val planning = openWithKnownTags()
        type("prova")
        key(listOf(Key.Enter))
        type("nova")
        key(listOf(Key.Enter))
        press("task-save")
        assertEquals(listOf("Prova", "nova"), planning.saved?.tags)
    }

    @Test
    fun aTagAlreadyOnTheCardIsNeitherOfferedNorAddedAgain() = runComposeUiTest {
        val planning = openWithKnownTags()
        pressInside("task-suggest-0")
        type("BASE")
        // "base" is on the card, so nothing is offered and Enter adds nothing.
        assertEquals(0, onAllNodesWithTag("task-suggestions").fetchSemanticsNodes().size)
        key(listOf(Key.Enter))
        pressInside("task-add-tag")
        press("task-save")
        assertEquals(listOf("base"), planning.saved?.tags)
    }

    @Test
    fun theLettersOfTheVimKeysOnlyTypeInTheField() = runComposeUiTest {
        val planning = openWithKnownTags()
        type("jk/gG")
        key(listOf(Key.J, Key.K, Key.G))
        onNodeWithTag("task-new-tag").assertTextContains("jk/gG", substring = true)
        press("task-save")
        // What was typed and not added is saved as the tag, and nothing else happened.
        assertEquals(listOf("jk/gG"), planning.saved?.tags)
    }

    @Test
    fun theSuggestionsAreThoseThatFitAndAreFree() {
        val known = listOf("base", "Prova", "projeto")
        assertEquals(listOf("base", "Prova", "projeto"), suggestTags(known, emptyList(), ""))
        assertEquals(listOf("Prova", "projeto"), suggestTags(known, emptyList(), "PRO"))
        assertEquals(listOf("pro", "xpro"), suggestTags(listOf("xpro", "pro"), emptyList(), "pro"))
        assertEquals(listOf("base"), suggestTags(known, listOf("PROVA", "Projeto"), ""))
        assertEquals(listOf("Prova"), suggestTags(listOf("base", "Prova"), emptyList(), "ov"))
        assertEquals("Prova", canonicalTag(known, " prova "))
        assertEquals("nova", canonicalTag(known, "nova"))
    }
}
