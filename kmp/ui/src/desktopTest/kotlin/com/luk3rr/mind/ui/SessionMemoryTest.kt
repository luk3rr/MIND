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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.SCREEN_TITLE_TAG
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import com.luk3rr.mind.ui.app.ThemeChoice
import kotlin.test.Test
import kotlin.test.assertEquals

private class Remembered(var place: LastPlace? = null) : SessionMemory {
    var chosen: ThemeChoice? = null

    override fun theme() = chosen

    override fun saveTheme(theme: ThemeChoice) {
        chosen = theme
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
        assertEquals(emptyList(), opened)

        press("Abrir")
        assertEquals(LastPlace("/data"), memory.place)
        onNodeWithTag("open-1").performClick()
        waitForIdle()
        press("Tempo")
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
        assertEquals(ThemeChoice.LIGHT, memory.chosen)
    }
}
