/*
 * Filename: CardIdScreenshots.kt
 * Created on: December 26, 2026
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.ui.app.BoardScreen
import com.luk3rr.mind.ui.app.PlanningModel
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of a board with card identifiers; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class CardIdScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun board() {
        if (folder == null) return
        val planning = ScriptedPlanning("Português" to null)
        val model = PlanningModel(planning)
        runBlocking {
            planning.createTask(TaskDraft("s0", "s0-l0", "Revisar crase"))
            planning.createTask(TaskDraft("s0", "s0-l1", "Questões de concordância nominal e verbal da lista 3"))
            planning.setPrefix("s0", "PORT")
            model.load()
        }
        for ((suffix, dark, width) in listOf(Triple("escuro", true, 1000), Triple("claro-estreito", false, 420))) {
            runComposeUiTest {
                setContent {
                    MindTheme(darkTheme = dark) {
                        Surface(Modifier.width(width.dp).height(720.dp), color = MaterialTheme.colorScheme.background) {
                            Box(Modifier.fillMaxSize().padding(16.dp)) {
                                BoardScreen(model, checkNotNull(model.plan).queue[0]) {}
                            }
                        }
                    }
                }
                waitForIdle()
                folder.mkdirs()
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(folder, "quadro-ids-$suffix.png"))
            }
        }
    }
}
