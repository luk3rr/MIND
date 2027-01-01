/*
 * Filename: AcervoScreenshots.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.ui.app.AcervoModel
import com.luk3rr.mind.ui.app.AcervoScreen
import com.luk3rr.mind.ui.theme.MindTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the Acervo in both themes; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class AcervoScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun shoot(
        name: String,
        dark: Boolean,
        acervo: ScriptedAcervo,
        chosen: Boolean = true,
        scroll: Int? = null,
    ) {
        val target = folder ?: return
        runComposeUiTest {
            val memory = Prefs().apply { if (chosen) this.chosen["acervo.folder"] = "/livros" }
            val model = AcervoModel({ ScriptedCore(ScriptedStudy(cards(1)), acervo = acervo) }, memory)
            setContent {
                MindTheme(darkTheme = dark) {
                    Surface(Modifier.width(1000.dp).height(760.dp), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize()) { AcervoScreen(model, onBack = {}) }
                    }
                }
            }
            if (chosen || acervo.fixed != null) {
                waitUntil(timeoutMillis = 5_000) { model.view != null }
                waitUntil(timeoutMillis = 5_000) { acervo.books.isEmpty() || model.view?.books?.isNotEmpty() == true }
            }
            scroll?.let { onNodeWithTag("acervo-books").performScrollToIndex(it) }
            waitForIdle()
            Thread.sleep(500)
            waitForIdle()
            target.mkdirs()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
        }
    }

    private fun library() = ScriptedAcervo(
        (
            LIBRARY.map { if (it.uid == "a") it.copy(author = "James Stewart") else it } + listOf(
                book("d", "Introdução à Economia", page = 120, opened = "2026-12-04T10:00:00.000Z")
                    .copy(author = "N. Autor Exemplo"),
                book("h", "Livro oculto").copy(hidden = true),
                book("e", "Física Básica", BookStatus.MISSING),
                book("f", "Manual protegido", BookStatus.LOCKED),
                book("g", "Arquivo quebrado", BookStatus.BROKEN),
                book("i", "Cartas do Farol", BookStatus.UNSUPPORTED)
                    .copy(format = "epub", formats = listOf("epub", "mobi")),
                book("j", "A Cidade de Vidro", page = 40).copy(formats = listOf("pdf", "epub")),
            )
            ).toMutableList(),
    ).apply { withCover += listOf("a", "c", "d", "b") }

    @Test
    fun screens() {
        for ((suffix, dark) in listOf("escuro" to true, "claro" to false)) {
            shoot("acervo-1-catalogo-$suffix", dark, library())
            shoot("acervo-2-escolher-pasta-$suffix", dark, ScriptedAcervo(), chosen = false)
            shoot("acervo-3-pasta-fora-do-ar-$suffix", dark, library().apply { reachable = false })
            shoot("acervo-4-vazio-$suffix", dark, ScriptedAcervo())
            val many = (1..60).map { book("n$it", "Livro $it") }.toMutableList()
            shoot("acervo-5-rolado-$suffix", dark, ScriptedAcervo(many), scroll = 30)
            val tablet = ScriptedAcervo(
                mutableListOf(
                    book("a", "Cálculo Vol. 1", page = 10).copy(managed = true, elsewhere = listOf("PC")),
                    remoteBook("r", "Princípios de Química"),
                    remoteBook("w", "Álgebra Linear").copy(wished = true),
                    remoteBook("n", "Cálculo Vol. 2").copy(elsewhere = emptyList()),
                ),
            ).apply {
                fixed = "/livros"
                withCover += listOf("a", "r")
            }
            shoot("acervo-6-tablet-$suffix", dark, tablet, chosen = false)
        }
    }
}
