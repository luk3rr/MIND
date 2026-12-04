/*
 * Filename: ConfiguracoesScreenshots.kt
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.ui.app.ConfiguracoesModel
import com.luk3rr.mind.ui.app.ConfiguracoesScreen
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the settings screen; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class ConfiguracoesScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun screens() {
        val target = folder ?: return
        for ((suffix, dark, width) in listOf(
            Triple("desktop-escuro", true, 1000),
            Triple("tablet-claro", false, 800),
        )) {
            runComposeUiTest {
                val settings = ScriptedSettings(keySource = KeySource.STORED, consentAt = "2026-03-15T12:11:00.000Z")
                val model = ConfiguracoesModel(ScriptedCore(ScriptedStudy(cards(1)), settings = settings))
                runBlocking { model.load() }
                setContent {
                    MindTheme(darkTheme = dark) {
                        Surface(
                            Modifier.width(width.dp).height(1500.dp),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            Box(Modifier.fillMaxSize().padding(24.dp)) { ConfiguracoesScreen(model, canWrite = true) }
                        }
                    }
                }
                waitForIdle()
                ImageIO.write(
                    onRoot().captureToImage().toAwtImage(),
                    "png",
                    File(target.also { it.mkdirs() }, "configuracoes-$suffix.png"),
                )
            }
        }
    }
}
