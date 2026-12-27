/*
 * Filename: ButtonLabelTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.actionColumn
import com.luk3rr.mind.ui.controls.textColumn
import com.luk3rr.mind.ui.theme.MindTheme
import kotlin.test.Test
import kotlin.test.assertTrue

private const val WIDE = 900
private const val TABLET = 600
private const val HEIGHT = 400
private const val LARGE = 1.3f
private val TWO_LINES = 30.dp
private val TOO_NARROW = 40.dp
private val COLUMN = 64.dp

@OptIn(ExperimentalTestApi::class)
class ButtonLabelTest {
    private fun DesktopComposeUiTest.assertOneLine(tag: String) {
        val height = onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot().height
        assertTrue(height < TWO_LINES, "$tag is $height tall")
    }

    @Test
    fun theWordOfAButtonNeverBreaksHoweverNarrowItsPlaceIs() = runDesktopComposeUiTest(WIDE, HEIGHT) {
        setContent {
            MindTheme(darkTheme = true) {
                Box(Modifier.width(TOO_NARROW)) { DangerButton({}) { Text("Apagar", Modifier.testTag("danger")) } }
                Box(Modifier.width(TOO_NARROW)) { OutlinedButton({}) { Text("Remover", Modifier.testTag("outlined")) } }
                Box(Modifier.width(TOO_NARROW)) { TextButton({}) { Text("Descartar", Modifier.testTag("text")) } }
            }
        }
        listOf("danger", "outlined", "text").forEach { assertOneLine(it) }
    }

    private fun actionsOfARow(width: Int, textScale: Float) = runDesktopComposeUiTest(width, HEIGHT) {
        val columns = listOf(
            textColumn<String>("Material", 110.dp, grow = 1f, primary = true) { "Um material de título bem comprido" },
            actionColumn<String>(COLUMN) { DangerButton({}) { Text("Apagar este item", Modifier.testTag(it)) } },
        )
        setContent { MindTheme(darkTheme = true, textScale = textScale) { DataTable(columns, listOf("a"), { it }) } }
        assertOneLine("a")
    }

    @Test
    fun theColumnOfActionsIsAsWideAsItsButtons() = actionsOfARow(WIDE, 1f)

    @Test
    fun theColumnOfActionsGivesRoomInATabletWithLargeLetters() = actionsOfARow(TABLET, LARGE)
}
