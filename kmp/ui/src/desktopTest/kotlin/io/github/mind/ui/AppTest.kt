/*
 * Filename: AppTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package io.github.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test

class AppTest {
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun showsTheNameAndTheContractVersion() =
        runComposeUiTest {
            setContent { App() }
            onNodeWithText("MIND").assertExists()
            onNodeWithText("contract v2").assertExists()
        }
}
