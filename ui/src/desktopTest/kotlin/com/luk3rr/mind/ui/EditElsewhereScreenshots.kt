/*
 * Filename: EditElsewhereScreenshots.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.ChangedElsewhere
import com.luk3rr.mind.ui.app.EditState
import com.luk3rr.mind.ui.theme.MindTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the notice in the editor; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class EditElsewhereScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun screens() {
        if (folder == null) return
        for ((suffix, dark) in listOf("claro" to false, "escuro" to true)) {
            for (confirm in listOf(false, true)) {
                runComposeUiTest {
                    val mine = reviewItem(7, "Pergunta 7", "Resposta 7", status = "approved")
                    val state = EditState(mine)
                    val memory = ChangedElsewhere().also {
                        it.newer = mine.copy(front = "Pergunta de outro aparelho")
                    }
                    setContent {
                        MindTheme(darkTheme = dark) {
                            Surface(
                                Modifier.width(420.dp).height(200.dp),
                                color = MaterialTheme.colorScheme.background,
                            ) {
                                Column(Modifier.padding(16.dp)) { ChangedElsewhere(memory, state) }
                            }
                        }
                    }
                    waitForIdle()
                    if (confirm) {
                        onNodeWithTag("edit-elsewhere-see").performClick()
                        waitForIdle()
                    }
                    val name = "editor-aviso-${if (confirm) "confirmar" else "aviso"}-$suffix"
                    ImageIO.write(
                        onRoot().captureToImage().toAwtImage(),
                        "png",
                        File(folder.also { it.mkdirs() }, "$name.png"),
                    )
                }
            }
        }
    }
}
