/*
 * Filename: RevisaoScreenshots.kt
 * Created on: November 30, 2026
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
import com.luk3rr.mind.ui.app.ImportModel
import com.luk3rr.mind.ui.app.NovoItemForm
import com.luk3rr.mind.ui.app.NovoItemModel
import com.luk3rr.mind.ui.app.RevisaoModel
import com.luk3rr.mind.ui.app.RevisaoScreen
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the review screens; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class RevisaoScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun shoot(
        name: String,
        dark: Boolean,
        width: Int,
        prepare: suspend (RevisaoModel, NovoItemModel) -> Unit = { _, _ -> },
    ) {
        val target = folder ?: return
        runComposeUiTest {
            val core =
                ScriptedCore(
                    ScriptedStudy(cards(1)),
                    library = library(),
                    review = review(),
                    authoring = ScriptedAuthoring(),
                )
            val model = RevisaoModel(core, 1)
            val novo = NovoItemModel(core, 1)
            runBlocking {
                model.load()
                prepare(model, novo)
            }
            setContent {
                MindTheme(darkTheme = dark) {
                    Surface(Modifier.width(width.dp).height(1000.dp), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize().padding(24.dp)) {
                            RevisaoScreen(model, novo, ImportModel(core, 1), canWrite = true)
                        }
                    }
                }
            }
            waitForIdle()
            target.mkdirs()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
        }
    }

    private fun shootForm(name: String, dark: Boolean, width: Int, prepare: suspend (NovoItemModel) -> Unit) {
        val target = folder ?: return
        runComposeUiTest {
            val core =
                ScriptedCore(
                    ScriptedStudy(cards(1)),
                    library = library(),
                    authoring = ScriptedAuthoring(),
                    assist = ScriptedAssist(
                        com.luk3rr.mind.core.contract.CardDraft(
                            com.luk3rr.mind.core.contract.CardSubtype.QA,
                            "O que é uma célula?",
                            "A unidade básica da vida.",
                        ),
                    ),
                )
            val novo = NovoItemModel(core, 1)
            runBlocking {
                novo.start()
                prepare(novo)
            }
            setContent {
                MindTheme(darkTheme = dark) {
                    Surface(Modifier.width(width.dp).height(1300.dp), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize().padding(24.dp)) { NovoItemForm(novo) }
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
            shoot("revisao-1-geracoes-$suffix", dark, width)
            shoot("revisao-2-rascunhos-$suffix", dark, width) { m, _ -> m.open(m.runs.first { run -> run.id == 1 }) }
            shoot("revisao-3-lote-$suffix", dark, width) { m, _ ->
                m.open(m.runs.first { run -> run.id == 1 })
                m.toggle(1)
                m.toggle(3)
            }
            shootForm("novo-1-card-$suffix", dark, width) {
                it.front = "O que é uma célula?"
                it.back = "A unidade básica da vida."
                it.topic = "Citologia"
            }
            shootForm("novo-2-questao-fonte-$suffix", dark, width) {
                it.isQuestion = true
                it.chooseQuestionSubtype(com.luk3rr.mind.core.contract.QuestionSubtype.CERTO_ERRADO)
                it.statement = "A mitocôndria produz energia."
                it.answer = "C"
                it.explanation = "A respiração celular acontece nela."
                it.materialId = 1
                it.page = "1"
                it.quote = "inteiro: a mitocôndria produz energia"
                it.check()
            }
            shootForm("novo-3-ajuda-do-modelo-$suffix", dark, width) {
                it.front = "O que é celula"
                it.back = "unidade da vida"
                it.ask(com.luk3rr.mind.core.contract.AssistAction.IMPROVE)
            }
            shoot("revisao-4-questao-$suffix", dark, width) { m, _ -> m.open(m.runs.first { run -> run.id == 2 }) }
        }
    }
}
