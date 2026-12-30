/*
 * Filename: CoverCardSizeTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

/** A phone, a narrow tablet and a wide window. */
private val WIDTHS = listOf(384, 780, 1800)

/** The letters of the system at their normal size and much bigger. */
private val LETTERS = listOf(1f, 1.5f)

/** Tall enough for every card to be drawn. */
private const val TALL = 5000

private const val LONG_TITLE = "7. Correlação Verbal, Vozes Verbais e Tudo o Que Mais Couber Num Título"

/** Whatever a card of a cover says, it has the size of the others of its grid. */
@OptIn(ExperimentalTestApi::class)
class CoverCardSizeTest {
    private val materials = listOf(
        material(1, "Crase").copy(pageCount = 137),
        material(2, LONG_TITLE).copy(pageCount = 129, lastPage = 129, read = true),
        material(3, "Oração").copy(pageCount = 1200, lastPage = 1023),
        material(4, "Sem páginas"),
        material(5, "Falhou", status = "failed").copy(kind = "web"),
        material(6, "Terminado sem o arquivo aqui").copy(pageCount = 129, lastPage = 129, read = true),
    )

    private val books = listOf(
        book("a", "Cálculo", page = 200),
        book("b", LONG_TITLE).copy(author = "Uma autora de nome comprido e mais um autor"),
        remoteBook("c", "Química"),
        remoteBook("d", "Redes").copy(wished = true),
        book("e", "Baixado").copy(managed = true, relPath = "uma pasta de nome bem comprido/x.pdf"),
        book("f", "Trancado", BookStatus.LOCKED),
    )

    private fun ComposeUiTest.assertSameSize(tags: List<String>) {
        val sizes = tags.map { tag ->
            val bounds = onNodeWithTag(tag).getUnclippedBoundsInRoot()
            tag to (bounds.right - bounds.left to bounds.bottom - bounds.top)
        }
        assertEquals(1, sizes.map { it.second }.distinct().size, "Cards of different sizes: $sizes")
    }

    private fun eachWindow(block: ComposeUiTest.(ScriptedCore, Int) -> Unit) {
        for (width in WIDTHS) {
            for (letters in LETTERS) {
                runDesktopComposeUiTest(width, TALL) {
                    val library = ScriptedLibrary(materials.toMutableList()).apply { missing = listOf(6) }
                    val acervo = ScriptedAcervo(books.toMutableList(), folders = setOf("/app/books"))
                        .apply { fixed = "/app/books" }
                    val core = ScriptedCore(ScriptedStudy(cards(1)), library = library, acervo = acervo)
                    show(core, width, density = Density(1f, letters))
                    goTo(Section.BIBLIOTECA)
                    waitForIdle()
                    block(core, width)
                }
            }
        }
    }

    @Test
    fun everyMaterialCardHasTheSameSize() = eachWindow { _, _ ->
        assertSameSize(materials.map { "material-${it.id}" })
        onNodeWithTag("material-progress-2", useUnmergedTree = true).assertTextEquals("129 páginas")
        onNodeWithTag("material-progress-6", useUnmergedTree = true).assertTextEquals("Pág. 129 de 129")
    }

    @Test
    fun everyBookCardHasTheSameSize() = eachWindow { _, _ ->
        onNodeWithText("Acervo").performClick()
        waitForIdle()
        assertSameSize(books.map { "book-${it.uid}" })
    }
}
