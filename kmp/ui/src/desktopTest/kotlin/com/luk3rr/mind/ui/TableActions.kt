/*
 * Filename: TableActions.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

/** The text of a cell of the row of a table that has the tag [row]. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.onCell(row: String, text: String) =
    onNode(hasText(text) and hasAnyAncestor(hasTestTag(row)), useUnmergedTree = true)

/** Opens the menu of less used actions tagged [menu] and chooses the one tagged [action]. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.chooseFromMenu(menu: String, action: String) {
    onNodeWithTag(menu).performScrollTo().performClick()
    waitForIdle()
    onNodeWithTag(action).performClick()
    waitForIdle()
}
