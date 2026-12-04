/*
 * Filename: OfflineImagesTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private const val WAIT_MS = 10_000L

@OptIn(ExperimentalTestApi::class)
class OfflineImagesTest {
    private fun shows(markdown: String) = runComposeUiTest {
        setContent { CardMarkdown(markdown) }
        waitUntil(timeoutMillis = WAIT_MS) {
            onAllNodesWithText("imagem: ciclo de Krebs", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun anImageInTheMiddleOfAParagraphIsShownAsText() =
        shows("Antes ![ciclo de Krebs](https://example.com/krebs.png) depois")

    @Test
    fun anImageByItselfIsShownAsText() = shows("Antes\n\n![ciclo de Krebs](https://example.com/krebs.png)\n\ndepois")

    @Test
    fun anImageByReferenceOrInHtmlIsShownAsText() {
        shows("![ciclo de Krebs][fig]\n\n[fig]: https://example.com/krebs.png")
        shows("""<img src="https://example.com/krebs.png" alt="ciclo de Krebs">""")
    }

    @Test
    fun noImageSyntaxIsLeftForTheLibraryToFetch() {
        val input =
            "a ![x](http://a/b.png) b ![y][r] c <IMG SRC='http://a/c.png' ALT='z'> d <img src=http://a/d.png>\n" +
                "[r]: http://a/e.png"
        val cleaned = withoutImages(input)
        assertFalse("http://a/b" in cleaned || "http://a/c" in cleaned || "http://a/d" in cleaned)
        assertEquals(
            "a [imagem: x] b [imagem: y] c [imagem: z] d [imagem: sem descrição]\n[r]: http://a/e.png",
            cleaned,
        )
    }

    @Test
    fun theTextThatStandsForAnImageNamesItOrSaysItHasNoDescription() {
        assertEquals("[imagem: ciclo de Krebs]", imagePlaceholder("ciclo de Krebs"))
        assertEquals("[imagem: sem descrição]", imagePlaceholder("  "))
        assertEquals("sem imagens, só texto e \$x^2\$", withoutImages("sem imagens, só texto e \$x^2\$"))
    }
}
