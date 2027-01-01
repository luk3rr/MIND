/*
 * Filename: ReaderPhoneTest.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test

private const val WIDTH = 390f
private const val HEIGHT = 780f

/** The reader on a screen as narrow as that of a phone. */
@OptIn(ExperimentalTestApi::class)
class ReaderPhoneTest {
    private fun phone(test: ComposeUiTest.() -> Unit) = runSkikoComposeUiTest(Size(WIDTH, HEIGHT)) {
        show(
            ScriptedCore(
                ScriptedStudy(cards(1)),
                library = library(),
                authoring = ScriptedAuthoring(),
                reader = ScriptedReader(pages = 3),
            ),
            keyboardHints = false,
        )
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-1").performScrollTo()
        onNodeWithTag("open-material-1").performClick()
        waitForIdle()
        test()
    }

    private fun ComposeUiTest.tap(across: Float) {
        onNodeWithTag("reader-area").performTouchInput { click(Offset(width * across, height * 0.5f)) }
        waitForIdle()
    }

    private fun ComposeUiTest.isOn(page: Int) = onNodeWithTag("reader-position").assertTextContains("Página $page de 3")

    @Test
    fun tappingTheSidesTurnsThePageAndTheMiddleDoesNot() = phone {
        tap(0.95f)
        tap(0.95f)
        isOn(3)
        tap(0.05f)
        isOn(2)
        tap(0.5f)
        isOn(2)
    }

    @Test
    fun theArrowsAreUnderThePagesAndTheRestIsInTheMenu() = phone {
        onNodeWithTag("reader-next").performClick()
        waitForIdle()
        isOn(2)
        onNodeWithTag("reader-query").assertDoesNotExist()
        onNodeWithTag("reader-menu").performClick()
        onNodeWithTag("reader-panel").assertExists()
        onNodeWithTag("reader-find").performClick()
        waitForIdle()
        onNodeWithTag("reader-query").assertExists()
    }
}
