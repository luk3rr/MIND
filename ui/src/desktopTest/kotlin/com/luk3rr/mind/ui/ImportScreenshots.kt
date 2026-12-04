/*
 * Filename: ImportScreenshots.kt
 * Created on: December 2, 2026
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
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.ImportModel
import com.luk3rr.mind.ui.app.ImportScreen
import com.luk3rr.mind.ui.app.LocalFileChooser
import com.luk3rr.mind.ui.app.LocalFileSaver
import com.luk3rr.mind.ui.app.PickedFile
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the import screen; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class ImportScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun shoot(name: String, dark: Boolean, width: Int, prepare: suspend (ImportModel) -> Unit) {
        val target = folder ?: return
        runComposeUiTest {
            val core = ScriptedCore(ScriptedStudy(cards(1)), imports = ScriptedImport())
            val model = ImportModel(core, 1)
            runBlocking {
                model.open()
                prepare(model)
            }
            setContent {
                CompositionLocalProvider(
                    LocalFileChooser provides { PickedFile("cartoes.csv", ByteArray(0)) },
                    LocalFileSaver provides { _, _ -> true },
                ) {
                    MindTheme(darkTheme = dark) {
                        Surface(
                            Modifier.width(width.dp).height(1100.dp),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            Box(Modifier.fillMaxSize().padding(24.dp)) { ImportScreen(model) }
                        }
                    }
                }
            }
            waitForIdle()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(target.also { it.mkdirs() }, "$name.png"))
        }
    }

    @Test
    fun screens() {
        for ((suffix, dark, width) in listOf(
            Triple("desktop-escuro", true, 1000),
            Triple("tablet-claro", false, 800),
        )) {
            shoot("importar-1-inicio-$suffix", dark, width) {}
            shoot("importar-2-previa-$suffix", dark, width) {
                it.choose(PickedFile("cartoes.csv", ByteArray(0)))
                it.toggle(5)
            }
            shoot("importar-3-resultado-$suffix", dark, width) {
                it.choose(PickedFile("cartoes.csv", ByteArray(0)))
                it.commit()
            }
        }
    }
}
