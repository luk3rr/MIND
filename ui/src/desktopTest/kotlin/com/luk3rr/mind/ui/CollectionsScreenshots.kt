/*
 * Filename: CollectionsScreenshots.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.ui.app.AppModel
import com.luk3rr.mind.ui.app.Stage
import com.luk3rr.mind.ui.app.WorkspacesScreen
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the collections on the screen of workspaces; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class CollectionsScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun core() = ScriptedCore(
        ScriptedStudy(cards(1)),
        workspaces = ScriptedWorkspaces(
            mutableListOf(
                WorkspaceInfo(1, "Biologia", "2026-03-10T15:00:00.000Z"),
                WorkspaceInfo(2, "Cálculo", "2026-03-11T15:00:00.000Z"),
                WorkspaceInfo(3, "Química", "2026-03-12T15:00:00.000Z"),
            ),
        ),
        collections = ScriptedCollections(
            mutableListOf(
                ScriptedCollection("c1", "Concurso A", mutableSetOf(1, 2)),
                ScriptedCollection("c2", "Concurso B", mutableSetOf(2)),
            ),
            absent = 1,
        ),
    )

    private fun ComposeUiTest.draw(dark: Boolean, width: Int) {
        val model = AppModel({ core() }, "/data")
        runBlocking { model.openFolder() }
        setContent {
            MindTheme(darkTheme = dark) {
                Surface(Modifier.width(width.dp).height(640.dp), color = MaterialTheme.colorScheme.background) {
                    Box { WorkspacesScreen(model, model.stage as Stage.Workspaces) {} }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.save(name: String, dialog: Boolean = false) {
        val node = if (dialog) onNode(isDialog()) else onRoot()
        ImageIO.write(node.captureToImage().toAwtImage(), "png", File(folder.also { it?.mkdirs() }, "$name.png"))
    }

    @Test
    fun screens() {
        if (folder == null) return
        for ((suffix, dark, width) in listOf(Triple("escuro", true, 1000), Triple("claro-estreito", false, 420))) {
            runComposeUiTest {
                draw(dark, width)
                onNodeWithTag(if (width < 700) "collections-open" else "collection-c1").performClick()
                waitForIdle()
                save("colecoes-lista-$suffix")
            }
            runComposeUiTest {
                draw(dark, width)
                chooseFromMenu("workspace-more-2", "collections-2")
                waitForIdle()
                save("colecoes-marcar-$suffix", dialog = true)
            }
            runComposeUiTest {
                draw(dark, width)
                if (width < 700) onNodeWithTag("collections-open").performClick()
                onNodeWithTag("collection-more-c1").performClick()
                onNodeWithTag("collection-delete-c1").performClick()
                waitForIdle()
                save("colecoes-apagar-$suffix", dialog = true)
            }
        }
    }
}
