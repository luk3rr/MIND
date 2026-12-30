/*
 * Filename: NameTipScreensTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.WORKSPACE_MENU_TAG
import com.luk3rr.mind.ui.controls.NAME_TIP_TAG
import com.luk3rr.mind.ui.controls.TIP_DELAY_MS
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MATERIAL = "1. Apresentação da disciplina e revisão de conjuntos"
private const val WORKSPACE = "[E] Probabilidade, Estatística e Processos Estocásticos"

/** The full names over the tab of a PDF, the workspace of the side menu and a cover, with fictitious long names. */
@OptIn(ExperimentalTestApi::class)
class NameTipScreensTest {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun ComposeUiTest.open(theme: String) {
        val library = library().apply { materials[0] = material(1, MATERIAL) }
        val core = ScriptedCore(
            ScriptedStudy(cards(1)),
            library = library,
            reader = ScriptedReader(title = MATERIAL),
            workspaces = ScriptedWorkspaces(mutableListOf(WorkspaceInfo(1, WORKSPACE, "2026-03-10T15:00:00.000Z"))),
        )
        show(core, width = WIDE, memory = Prefs().apply { chosen["theme"] = theme })
        goTo(Section.BIBLIOTECA)
        waitForIdle()
    }

    private fun ComposeUiTest.hover(tag: String, name: String, shot: String) {
        onNodeWithTag(tag, useUnmergedTree = true).performMouseInput { enter(center) }
        mainClock.advanceTimeBy(TIP_DELAY_MS + 100)
        waitForIdle()
        onNodeWithTag(NAME_TIP_TAG, useUnmergedTree = true).onChild().assertTextEquals(name)
        folder?.let { target ->
            target.mkdirs()
            val roots = onAllNodes(isRoot())
            for (at in 0..roots.fetchSemanticsNodes().lastIndex) {
                ImageIO.write(roots[at].captureToImage().toAwtImage(), "png", File(target, "$shot-$at.png"))
            }
        }
        onNodeWithTag(tag, useUnmergedTree = true).performMouseInput { exit() }
        waitForIdle()
        assertEquals(0, onAllNodesWithTag(NAME_TIP_TAG).fetchSemanticsNodes().size)
    }

    @Test
    fun theTabTheWorkspaceAndTheCoverTellTheirNames() {
        for (theme in listOf("DARK", "LIGHT")) {
            runDesktopComposeUiTest(WIDE, HEIGHT) {
                open(theme)
                hover(WORKSPACE_MENU_TAG, WORKSPACE, "workspace-$theme")
                onNodeWithTag("open-material-1").performScrollTo().performClick()
                waitForIdle()
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithTag("reader-area").fetchSemanticsNodes().size == 1
                }
                hover("pdf-tab-0", MATERIAL, "tab-$theme")
            }
        }
    }

    private companion object {
        const val WIDE = 1100
        const val HEIGHT = 600
    }
}
