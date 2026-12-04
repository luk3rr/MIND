/*
 * Filename: BackupScreenshots.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the list of workspaces with the backup buttons; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class BackupScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun screens() {
        val target = folder ?: return
        for (width in listOf(1000, 800)) {
            runComposeUiTest {
                setContent {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.width(width.dp).fillMaxHeight(),
                    ) {
                        com.luk3rr.mind.ui.app.MindApp(
                            { ScriptedCore(ScriptedStudy(cards(1)), backup = ScriptedBackup()) },
                            "/data",
                            { NOW },
                            { 0 },
                            saveBackup = { _, _ -> true },
                            chooseBackup = { null },
                        )
                    }
                }
                onNodeWithText("Abrir").performClick()
                waitForIdle()
                target.mkdirs()
                ImageIO.write(
                    onRoot().captureToImage().toAwtImage(),
                    "png",
                    File(target, "backup-workspaces-$width.png"),
                )
            }
        }
    }
}
