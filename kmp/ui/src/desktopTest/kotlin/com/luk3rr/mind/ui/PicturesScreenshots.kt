/*
 * Filename: PicturesScreenshots.kt
 * Created on: December 1, 2026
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
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.QuestionOption
import com.luk3rr.mind.core.contract.QuestionView
import com.luk3rr.mind.ui.app.LocalPictures
import com.luk3rr.mind.ui.app.NovoItemModel
import com.luk3rr.mind.ui.app.PictureLoader
import com.luk3rr.mind.ui.app.QuestionBody
import com.luk3rr.mind.ui.app.RevisaoModel
import com.luk3rr.mind.ui.app.RevisaoScreen
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the screens that show the pictures of items; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class PicturesScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)
    private val images = Json.parseToJsonElement(
        "{\"statement\":[{\"hash\":\"$THERE\",\"alt\":\"Xadrez\"}],\"option.A\":[{\"hash\":\"$THERE\"}]," +
            "\"explanation\":[{\"hash\":\"$GONE\",\"alt\":\"Esquema perdido\"}]}",
    ).jsonObject

    private val cardImages = Json.parseToJsonElement(
        "{\"front\":[{\"hash\":\"$THERE\",\"alt\":\"Xadrez\"}]," +
            "\"back\":[{\"hash\":\"$GONE\",\"alt\":\"Esquema perdido\"}]}",
    ).jsonObject

    private fun shoot(
        name: String,
        dark: Boolean,
        width: Int,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        val target = folder ?: return
        runComposeUiTest {
            val core = ScriptedCore(ScriptedStudy(cards(1)), images = ScriptedImages())
            setContent {
                CompositionLocalProvider(LocalPictures provides PictureLoader(core, 1)) {
                    MindTheme(darkTheme = dark) {
                        Surface(Modifier.width(width.dp).height(900.dp), color = MaterialTheme.colorScheme.background) {
                            Box(Modifier.fillMaxSize().padding(24.dp)) { content() }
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
            shoot("imagens-1-questao-$suffix", dark, width) {
                QuestionBody(
                    QuestionView(
                        1,
                        "Qual figura mostra o padrão?",
                        "multiple_choice",
                        null,
                        listOf(QuestionOption("A", "Esta"), QuestionOption("B", "Outra")),
                        images,
                    ),
                    chosen = "A",
                    enabled = true,
                    onChoose = {},
                )
            }
            shoot("imagens-2-revisao-$suffix", dark, width) {
                val review = review()
                review.items.add(0, reviewItem(9, "Qual figura?", "Esta.", runId = 1).copy(images = cardImages))
                val core = ScriptedCore(ScriptedStudy(cards(1)), review = review, images = ScriptedImages())
                val model = RevisaoModel(core, 1)
                runBlocking {
                    model.load()
                    model.open(model.runs.first { it.id == 1 })
                }
                RevisaoScreen(model, NovoItemModel(core, 1), canWrite = true)
            }
        }
    }
}
