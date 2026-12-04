/*
 * Filename: PracticeScreenshots.kt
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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.ui.app.PraticarModel
import com.luk3rr.mind.ui.app.PraticarScreen
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the filters of the Practice screen; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class PracticeScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun shoot(name: String, dark: Boolean, width: Int, choose: Boolean) {
        val target = folder ?: return
        runComposeUiTest {
            val practice = ScriptedPractice(listOf(1, 2, 3))
            practice.facetsOf = StudyFacets(
                listOf(Facet(JsonPrimitive(1), "Química", 12), Facet(JsonPrimitive(2), "Geologia", 5)),
                listOf(Facet(JsonPrimitive(7), "Apostila de química", 9)),
                listOf(Facet(JsonPrimitive("multipla_escolha"), "Múltipla escolha", 15)),
                0,
                19,
            )
            val model = PraticarModel(ScriptedCore(ScriptedStudy(cards(1)), practice = practice), 1, { NOW })
            runBlocking { model.start() }
            if (choose) runBlocking { model.setFilter(com.luk3rr.mind.core.contract.StudyFilter(topicId = 1)) }
            setContent {
                MindTheme(darkTheme = dark) {
                    Surface(Modifier.width(width.dp).height(900.dp), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize().padding(24.dp)) {
                            PraticarScreen(model, keyboardHints = dark, canWrite = true, onPending = {})
                        }
                    }
                }
            }
            waitForIdle()
            target.mkdirs()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
        }
    }

    @Test
    fun filters() {
        shoot("praticar-filtros-desktop-escuro", dark = true, width = 1000, choose = false)
        shoot("praticar-filtros-tablet-claro", dark = false, width = 800, choose = false)
        shoot("praticar-topico-desktop-escuro", dark = true, width = 1000, choose = true)
        shoot("praticar-topico-tablet-claro", dark = false, width = 800, choose = true)
    }
}
