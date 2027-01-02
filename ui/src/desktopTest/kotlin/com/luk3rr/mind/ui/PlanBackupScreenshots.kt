/*
 * Filename: PlanBackupScreenshots.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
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
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.planning.PlanningCounts
import com.luk3rr.mind.ui.app.BackupChooser
import com.luk3rr.mind.ui.app.CicloScreen
import com.luk3rr.mind.ui.app.LocalBackupChooser
import com.luk3rr.mind.ui.app.LocalBackupSaver
import com.luk3rr.mind.ui.app.PlanDialogs
import com.luk3rr.mind.ui.app.PlanningModel
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the backup of the planning; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class PlanBackupScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private val chooser: BackupChooser = {
        object : ByteSource {
            override val name = "mind-planejamento-1999-01-10.zip"

            override suspend fun read(buffer: ByteArray) = -1

            override fun close() = Unit
        }
    }

    private fun ComposeUiTest.draw(model: PlanningModel, dark: Boolean, width: Int) {
        setContent {
            CompositionLocalProvider(LocalBackupSaver provides { _, _ -> true }, LocalBackupChooser provides chooser) {
                MindTheme(darkTheme = dark) {
                    Surface(Modifier.width(width.dp).height(640.dp), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize().padding(16.dp)) {
                            CicloScreen(model)
                            PlanDialogs(model) { 0 }
                        }
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.save(name: String, dialog: Boolean = false) {
        val node = if (dialog) onNode(isDialog()) else onRoot()
        ImageIO.write(node.captureToImage().toAwtImage(), "png", File(folder.also { it?.mkdirs() }, "$name.png"))
    }

    private fun loaded(planning: ScriptedPlanning) = PlanningModel(planning).also { runBlocking { it.load() } }

    @Test
    fun screens() {
        if (folder == null) return
        for ((suffix, dark, width) in listOf(Triple("escuro", true, 1000), Triple("claro-estreito", false, 420))) {
            val full = ScriptedPlanning("Álgebra" to null, "Biologia" to 5)
            full.offered = full.offered.copy(current = PlanningCounts(2, 1, 11))
            runComposeUiTest {
                val model = loaded(full)
                draw(model, dark, width)
                onNodeWithTag("plan-more").performClick()
                waitForIdle()
                onNodeWithTag("plan-import").performClick()
                waitForIdle()
                save("confirmar-$suffix", dialog = true)
                onNodeWithTag("import-confirm").performClick()
                waitForIdle()
                save("importado-$suffix")
            }
            runComposeUiTest {
                draw(loaded(ScriptedPlanning()), dark, width)
                save("vazio-$suffix")
            }
            runComposeUiTest {
                draw(loaded(ScriptedPlanning(failLoad = true)), dark, width)
                save("erro-$suffix")
            }
        }
    }
}
