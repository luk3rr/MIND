/*
 * Filename: WriterActiveBannerTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test

class WriterActiveBannerTest {
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun showsTheReadOnlyWarning() = runComposeUiTest {
        setContent { WriterActiveBanner() }
        onNodeWithText(WRITER_ACTIVE_MESSAGE).assertExists()
    }
}
