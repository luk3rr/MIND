/*
 * Filename: DataTableTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.theme.MindTheme
import kotlin.test.Test
import kotlin.test.assertTrue

private const val NARROW = 240
private const val PHONE = 360
private const val WIDE = 900
private const val HEIGHT = 400
private const val LARGE = 1.3f
private val TWO_LINES = 30.dp

@OptIn(ExperimentalTestApi::class)
class DataTableTest {
    private val columns = listOf(
        TableColumn<String>("Nome", 160.dp, grow = 1f, primary = true) { Text(it) },
        TableColumn<String>("Letras", 80.dp, numeric = true) { Text("${it.length} letras") },
    )

    private fun table(width: Int, check: DesktopComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width, HEIGHT) {
        setContent {
            MindTheme(darkTheme = true) { DataTable(columns, listOf("Biologia"), { it }, rowTag = { it }) }
        }
        check()
    }

    @Test
    fun aWideTableShowsEveryColumnUnderItsTitle() = table(WIDE) {
        onNodeWithText("NOME").assertIsDisplayed()
        onNodeWithText("LETRAS").assertIsDisplayed()
        onNodeWithText("8 letras").assertIsDisplayed()
    }

    @Test
    fun aNarrowTableKeepsTheMainColumnsAndOpensTheOthersUnderTheRow() = table(NARROW) {
        onNodeWithText("8 letras").assertDoesNotExist()

        onNodeWithTag("Biologia").performClick()

        onNodeWithText("Letras").assertIsDisplayed()
        onNodeWithText("8 letras").assertIsDisplayed()

        onNodeWithTag("Biologia").performClick()

        onNodeWithText("8 letras").assertDoesNotExist()
    }

    @Test
    fun theColumnsGrowWithTheLetters() = runDesktopComposeUiTest(WIDE, HEIGHT) {
        val narrow = listOf(TableColumn<String>("", 60.dp, primary = true) { Text(it, Modifier.testTag("cell")) })
        setContent { MindTheme(darkTheme = true, textScale = LARGE) { DataTable(narrow, listOf("Editar"), { it }) } }
        // In a column that stayed at its width, the word would break and the cell would be two lines tall.
        assertTrue(onNodeWithTag("cell").getBoundsInRoot().height < TWO_LINES)
    }

    private val narrowList = listOf(
        TableColumn<String>("", 32.dp, primary = true, leading = true) { Text("x", Modifier.testTag("mark")) },
        TableColumn("Item", 180.dp, grow = 1f, primary = true) { Text(it, Modifier.testTag("text"), maxLines = 2) },
        TableColumn("Itens", 160.dp, numeric = true, primary = true) { Text("3/5", Modifier.testTag("count")) },
    )

    private fun list(width: Int, check: DesktopComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width, HEIGHT) {
        setContent {
            MindTheme(darkTheme = true) { DataTable(narrowList, listOf("Qual a função da mitocôndria?"), { it }) }
        }
        check()
    }

    @Test
    fun aNarrowTableWithNoRoomForItsTextStacksTheRowsInsteadOfSqueezingIt() = list(PHONE) {
        val text = onNodeWithTag("text", useUnmergedTree = true).getBoundsInRoot()
        val count = onNodeWithTag("count", useUnmergedTree = true).getBoundsInRoot()

        assertTrue(text.width > 180.dp)
        assertTrue(count.top >= text.bottom)
        onNodeWithText("Itens").assertIsDisplayed()
        onNodeWithText("ITEM").assertDoesNotExist()
    }

    @Test
    fun aTableWithRoomForItsTextKeepsItsColumns() = list(WIDE) {
        onNodeWithText("ITEM").assertIsDisplayed()
        val text = onNodeWithTag("text", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(onNodeWithTag("count", useUnmergedTree = true).getBoundsInRoot().top < text.bottom)
    }
}
