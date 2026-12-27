/*
 * Filename: SessionMemoryTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.MENU_TOGGLE_TAG
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import kotlin.test.Test
import kotlin.test.assertEquals

private class Remembered(var place: LastPlace? = null) : SessionMemory {
    val chosen = mutableMapOf<String, String>()

    override fun preference(key: String) = chosen[key]

    override fun savePreference(key: String, value: String?) {
        if (value == null) chosen.remove(key) else chosen[key] = value
    }

    override fun load() = place

    override fun save(place: LastPlace) {
        this.place = place
    }
}

@OptIn(ExperimentalTestApi::class)
class SessionMemoryTest {
    private val core = ScriptedCore(ScriptedStudy(cards(1)))
    private val opened = mutableListOf<String>()

    private fun ComposeUiTest.start(memory: SessionMemory) {
        setContent {
            MindApp(
                { dir ->
                    opened += dir
                    core
                },
                "/data",
                { NOW },
                { 0 },
                memory = memory,
            )
        }
        waitForIdle()
    }

    private fun ComposeUiTest.press(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    @Test
    fun theFirstRunAsksForTheFolderAndRemembersWhereThePersonGoes() = runComposeUiTest {
        val memory = Remembered()
        start(memory)
        // The default folder is only looked at, to tell a new installation; one with data still asks to be opened.
        assertEquals(listOf("/data"), opened)
        assertEquals(null, memory.place)

        press("Abrir")
        assertEquals(LastPlace("/data"), memory.place)
        onNodeWithTag("open-1").performClick()
        waitForIdle()
        goTo(Section.TEMPO)
        assertEquals(LastPlace("/data", 1, Section.TEMPO), memory.place)
    }

    @Test
    fun theNextRunGoesBackToTheFolderTheWorkspaceAndTheSection() = runComposeUiTest {
        val memory = Remembered(LastPlace("/copy", 1, Section.TEMPO))
        start(memory)

        assertEquals(listOf("/copy"), opened)
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Tempo")
        assertEquals(LastPlace("/copy", 1, Section.TEMPO), memory.place)
    }

    @Test
    fun aRememberedWorkspaceThatIsGoneLeavesTheListOfWorkspaces() = runComposeUiTest {
        val memory = Remembered(LastPlace("/copy", 99, Section.TEMPO))
        start(memory)

        onNodeWithTag("open-1").assertIsDisplayed()
        assertEquals(LastPlace("/copy"), memory.place)
    }

    @Test
    fun aSectionThatThisRunDoesNotHaveFallsBackToToday() = runComposeUiTest {
        start(Remembered(LastPlace("/copy", 1, Section.DISPOSITIVOS)))

        onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Hoje")
    }

    @Test
    fun theThemeStartsDarkAndTheChoiceIsRemembered() = runComposeUiTest {
        val memory = Remembered(LastPlace("/dados", 1, Section.CONFIGURACOES))
        start(memory)
        onNodeWithTag("theme-DARK").assertIsSelected()

        onNodeWithTag("theme-LIGHT").performScrollTo().performClick()
        waitForIdle()

        onNodeWithTag("theme-LIGHT").assertIsSelected()
        assertEquals("LIGHT", memory.chosen["theme"])
    }

    @Test
    fun theMenuCollapsedAndTheSizeOfTheTextAreRemembered() = runComposeUiTest {
        val memory = Remembered(LastPlace("/dados", 1, Section.CONFIGURACOES))
        start(memory)
        onNodeWithTag("text-size-NORMAL").assertIsSelected()
        onNodeWithTag("text-size-LARGE").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(MENU_TOGGLE_TAG).performClick()
        waitForIdle()

        assertEquals("LARGE", memory.chosen["text-size"])
        assertEquals("collapsed", memory.chosen["menu"])
        // The names give way to the icons, which still say what they are to who cannot see them.
        onNodeWithText("Biblioteca").assertDoesNotExist()
        onNodeWithContentDescription("Biblioteca").performClick()
        waitForIdle()
        onNodeWithTag(SCREEN_TITLE_TAG).assertTextEquals("Materiais")
    }
}
