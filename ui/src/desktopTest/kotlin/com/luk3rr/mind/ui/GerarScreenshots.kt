/*
 * Filename: GerarScreenshots.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.DiscardNote
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.theme.MindTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the generation screen, inside the app; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class GerarScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun core(): ScriptedCore {
        val review = ScriptedReview()
        review.runs += run(1).copy(
            generated = 7,
            discardedInvalid = 2,
            discardedUnsupported = 1,
            rounds = 2,
            costUsd = 0.0214,
            pending = 7,
            discardLog = listOf(DiscardNote("quote_not_in_chunk", "O que é uma célula?")),
        )
        review.runs += run(2, "question", "certo_errado", "running").copy(progress = 0.4, generated = 3)
        review.items += reviewItem(1, "O que é uma célula?", "A unidade da vida.")
        return ScriptedCore(
            ScriptedStudy(cards(1)),
            library = library(),
            review = review,
            generation = ScriptedGeneration(review),
            topics = ScriptedTopics("Membranas"),
        )
    }

    private fun shoot(name: String, dark: Boolean, width: Int, height: Int, scrollTo: String? = null) {
        val target = folder ?: return
        runSkikoComposeUiTest(Size(width.toFloat(), height.toFloat())) {
            val core = core()
            setContent {
                MindTheme(darkTheme = dark) {
                    Surface(Modifier.width(width.dp).height(height.dp), color = MaterialTheme.colorScheme.background) {
                        MindApp({ core }, "/data", { NOW }, { 0 }, true)
                    }
                }
            }
            onNodeWithText("Abrir").performClick()
            onNodeWithTag("open-1").performClick()
            waitForIdle()
            goTo(Section.GERAR)
            waitForIdle()
            mainClock.advanceTimeBy(400)
            waitForIdle()
            scrollTo?.let { onNodeWithTag(it).performScrollTo() }
            waitForIdle()
            target.mkdirs()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
        }
    }

    @Test
    fun screens() {
        shoot("gerar-1-formulario-desktop-escuro", true, 1000, 800)
        shoot("gerar-2-geracoes-desktop-escuro", true, 1000, 800, "generation-review-1")
        shoot("gerar-3-tablet-claro", false, 800, 1280)
        shoot("gerar-4-largo-escuro", true, 2300, 1100)
        shoot("gerar-5-medio-claro", false, 1280, 800)
        shoot("gerar-6-limite-escuro", true, 1600, 900)
    }
}
