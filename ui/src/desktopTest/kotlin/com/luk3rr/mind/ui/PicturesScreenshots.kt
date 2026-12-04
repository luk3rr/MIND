/*
 * Filename: PicturesScreenshots.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.QuestionOption
import com.luk3rr.mind.core.contract.QuestionView
import com.luk3rr.mind.ui.app.BibliotecaModel
import com.luk3rr.mind.ui.app.BibliotecaScreen
import com.luk3rr.mind.ui.app.ImportModel
import com.luk3rr.mind.ui.app.LocalImagePicker
import com.luk3rr.mind.ui.app.LocalPictures
import com.luk3rr.mind.ui.app.NovoItemForm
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
        act: androidx.compose.ui.test.ComposeUiTest.() -> Unit = {},
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        val target = folder ?: return
        runComposeUiTest {
            val core = ScriptedCore(ScriptedStudy(cards(1)), images = ScriptedImages())
            setContent {
                CompositionLocalProvider(
                    LocalPictures provides PictureLoader(core, 1),
                    LocalImagePicker provides { null },
                ) {
                    MindTheme(darkTheme = dark) {
                        Surface(Modifier.width(width.dp).height(900.dp), color = MaterialTheme.colorScheme.background) {
                            Box(Modifier.fillMaxSize().padding(24.dp)) { content() }
                        }
                    }
                }
            }
            waitForIdle()
            act()
            waitForIdle()
            // A dialog is a root of its own, over the screen.
            ImageIO.write(
                onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(),
                "png",
                File(
                    target.also {
                        it.mkdirs()
                    },
                    "$name.png",
                ),
            )
        }
    }

    private fun shootAdjustment(suffix: String, dark: Boolean, width: Int) =
        shoot("imagens-5-ajuste-$suffix", dark, width, act = {
            onNodeWithTag("picture-edit-front-0").performScrollTo().performClick()
            waitForIdle()
            onNodeWithTag("adjust-right").performScrollTo().performClick()
        }) {
            val core = ScriptedCore(ScriptedStudy(cards(1)), library = library(), images = ScriptedImages())
            val novo = NovoItemModel(core, 1)
            runBlocking {
                novo.start()
                novo.images = cardImages
            }
            Column(Modifier.verticalScroll(rememberScrollState())) { NovoItemForm(novo) }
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
            shoot("imagens-3-novo-item-$suffix", dark, width) {
                val core = ScriptedCore(ScriptedStudy(cards(1)), library = library(), images = ScriptedImages())
                val novo = NovoItemModel(core, 1)
                runBlocking {
                    novo.start()
                    novo.front = ""
                    novo.back = "Resposta"
                    novo.images = cardImages
                }
                NovoItemForm(novo)
            }
            shootAdjustment(suffix, dark, width)
            shoot("imagens-4-biblioteca-$suffix", dark, width) {
                val one = ScriptedLibrary(materials = mutableListOf(material(1, "Biologia celular", chunks = 4)))
                val core = ScriptedCore(ScriptedStudy(cards(1)), library = one, images = ScriptedImages())
                val model = BibliotecaModel(core, 1)
                runBlocking {
                    model.load()
                    model.loadImageStats()
                }
                BibliotecaScreen(model, canWrite = true)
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
                RevisaoScreen(model, NovoItemModel(core, 1), ImportModel(core, 1), canWrite = true)
            }
        }
    }
}
