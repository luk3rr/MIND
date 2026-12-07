/*
 * Filename: WorkspaceSearchTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.app.findByName
import kotlin.test.Test
import kotlin.test.assertEquals

private val ALL = listOf(
    WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z"),
    WorkspaceInfo(2, "Cálculo", "2026-03-11T15:00:00.000Z"),
    WorkspaceInfo(3, "Química Orgânica", "2026-03-12T15:00:00.000Z"),
)

@OptIn(ExperimentalTestApi::class)
class WorkspaceSearchTest {
    @Test
    fun theFilterIgnoresCaseAndAccentsAndNeedsEveryWord() {
        assertEquals(listOf(2), findByName(ALL, "calculo").map { it.id })
        assertEquals(listOf(3), findByName(ALL, "ORGANICA quimica").map { it.id })
        assertEquals(emptyList(), findByName(ALL, "fisica"))
        assertEquals(ALL, findByName(ALL, "  "))
    }

    private fun core() = ScriptedCore(
        ScriptedStudy(cards(1)),
        workspaces = ScriptedWorkspaces(ALL.toMutableList()),
        collections = ScriptedCollections(mutableListOf(ScriptedCollection("c1", "Concurso", mutableSetOf(1, 2)))),
    )

    @Test
    fun theSearchNarrowsTheListAndCombinesWithTheChosenCollection() = runComposeUiTest {
        setContent { com.luk3rr.mind.ui.app.MindApp({ core() }, "/data", { NOW }, { 0 }) }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
        onNodeWithTag("workspace-search").performTextReplacement("cal")
        waitForIdle()
        onNodeWithTag("open-2").assertIsDisplayed()
        onAllNodesWithTag("open-1").assertCountEquals(0)
        onAllNodesWithTag("open-3").assertCountEquals(0)
        onNodeWithTag("collection-none").performClick()
        waitForIdle()
        onAllNodesWithTag("open-2").assertCountEquals(0)
        onNodeWithTag("workspaces-none-here").assertIsDisplayed()
        onNodeWithTag("collection-all").performClick()
        waitForIdle()
        onNodeWithTag("open-2").assertIsDisplayed()
    }
}
