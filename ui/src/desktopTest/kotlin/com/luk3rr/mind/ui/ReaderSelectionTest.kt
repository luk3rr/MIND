/*
 * Filename: ReaderSelectionTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.AuthoredOrigin
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.ItemSource
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.TextLine
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.areaBetween
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val A4_RATIO = 842f / 595f

private val LINES = listOf(
    TextLine("Primeira linha ", 50.0, 50.0, 140.0, 15.0),
    TextLine("segunda linha", 50.0, 66.0, 140.0, 15.0),
    TextLine("muito abaixo", 50.0, 700.0, 140.0, 15.0),
)

class ReaderAreaTest {
    @Test
    fun theCornersMayComeInAnyOrderAndAClickIsNoArea() {
        val area = assertNotNull(areaBetween(0.8, 1.4, -0.2, 0.5))
        assertEquals(PageBox(0.0, 0.5, 0.8, 0.5), area)
        assertNull(areaBetween(0.5, 0.5, 0.501, 0.9))
        assertNull(areaBetween(0.5, 0.5, 0.9, 0.5))
    }
}

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // the steps of marking a page are shared by what can be done with the mark
class ReaderSelectionTest {
    private val reader = ScriptedReader().apply { lines = LINES }
    private val authoring = ScriptedAuthoring()
    private val library = library()
    private val review = ScriptedReview(
        items = mutableListOf(
            reviewItem(1, "Mitocôndria", "Energia."),
            reviewItem(2, "Qual organela?", "", kind = "question", subtype = "multiple_choice", options = OPTIONS),
            reviewItem(3, "", "Só verso."),
        ),
    )
    private var catalog = listOf(listed(1, "Mitocôndria"), listed(2, "Qual organela?"), listed(3, ""))

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.mark(readOnly: Boolean = false) {
        show(
            ScriptedCore(
                ScriptedStudy(cards(1)),
                readOnly = readOnly,
                library = library,
                authoring = authoring,
                reader = reader,
                review = review,
            ).also { it.catalog = catalog },
        )
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-1").performScrollTo()
        click("open-material-1")
    }

    /**
     * Drags between two points given in fractions of the page, which may be taller than what is on screen; with [alt]
     * it draws an area instead of choosing text.
     */
    private fun ComposeUiTest.drag(from: Offset, to: Offset, alt: Boolean = false) {
        val page = rootOf("reader-page-1")
        val width = onNodeWithTag("reader-page-1").fetchSemanticsNode().size.width.toFloat()
        fun at(point: Offset) = page + Offset(width * point.x, width * A4_RATIO * point.y)
        Mouse(this, alt = alt).drag(at(from), at(to))
    }

    private val overTheLines = Offset(0.05f, 0.04f) to Offset(0.5f, 0.11f)

    private fun ComposeUiTest.save() {
        onNodeWithTag("novo-save").performClick()
        waitForIdle()
    }

    @Test
    fun aMarkedPassageBecomesACardThatKeepsItAsItsSource() = runComposeUiTest {
        mark()
        drag(overTheLines.first, overTheLines.second)
        onNodeWithTag("selection-info").assertTextContains("28 caracteres · p. 1")
        assertEquals(2, onAllNodesWithTag("reader-selected").fetchSemanticsNodes().size, "one box for each line")
        click("selection-copy")
        click("selection-card")
        onNodeWithTag("novo-front").performTextReplacement("O que diz a página?")
        onNodeWithTag("novo-back").performTextReplacement("Duas linhas.")
        save()
        val input = authoring.created.single()
        assertEquals(AuthoredOrigin.READER, input.origin)
        assertEquals(ItemSource(1, 1, "Primeira linha segunda linha"), input.source)
        onNodeWithTag("reader-created").assertExists()
    }

    @Test
    fun aDrawnAreaIsCutAndStartsAQuestionWithThePicture() = runComposeUiTest {
        reader.lines = emptyList()
        mark()
        drag(overTheLines.first, overTheLines.second, alt = true)
        onNodeWithTag("selection-info").assertTextContains("área · p. 1")
        assertEquals(0, onAllNodesWithTag("selection-card").fetchSemanticsNodes().size)
        onNodeWithTag("reader-picked").assertExists()
        click("selection-cut")
        val area = reader.cropped.single().rect
        assertTrue(area.width in 0.4..0.5 && area.height in 0.05..0.09, "$area")
        click("cut-question")
        onNodeWithTag("novo-statement").performTextReplacement("O que a figura mostra?")
        save()
        val input = authoring.created.single()
        val draft = input.draft as QuestionDraft
        assertTrue("statement" in assertNotNull(draft.images).jsonObject)
        assertNull(input.source)
        assertEquals(AuthoredOrigin.READER, input.origin)
    }

    @Test
    fun theTextCutAsAPictureAlsoStartsACardAndClosingTheBarForgetsIt() = runComposeUiTest {
        mark()
        drag(overTheLines.first, overTheLines.second)
        click("selection-cut")
        val box = reader.cropped.single()
        assertEquals(1, box.page)
        assertTrue(box.rect.width in 0.2..0.3 && box.rect.height in 0.03..0.05, "${box.rect}")
        click("cut-card")
        onNodeWithTag("novo-front").performTextReplacement("Frente")
        onNodeWithTag("novo-back").performTextReplacement("Verso")
        save()
        val images = assertNotNull((authoring.created.single().draft as CardDraft).images)
        assertTrue("front" in images.jsonObject)
        click("selection-dismiss")
        assertEquals(0, onAllNodesWithTag("selection-panel").fetchSemanticsNodes().size)
        assertEquals(0, onAllNodesWithTag("reader-selected").fetchSemanticsNodes().size)
    }

    @Test
    fun aReadOnlySessionMayOnlyCopy() = runComposeUiTest {
        mark(readOnly = true)
        drag(overTheLines.first, overTheLines.second)
        onNodeWithTag("selection-card").assertIsNotEnabled()
        onNodeWithTag("selection-generate").assertIsNotEnabled()
        onNodeWithTag("selection-cut").assertIsNotEnabled()
        click("selection-copy")
    }

    private fun ComposeUiTest.cutAndAttach() {
        mark()
        drag(overTheLines.first, overTheLines.second)
        click("selection-cut")
        click("cut-attach")
    }

    @Test
    fun aCutPictureGoesToTheEndOfAFieldOfAnItem() = runComposeUiTest {
        cutAndAttach()
        onNodeWithTag("attach-confirm").assertIsNotEnabled()
        onNodeWithTag("attach-query").performTextReplacement("organela")
        waitForIdle()
        onNodeWithTag("attach-item-1").assertDoesNotExist()
        click("attach-item-2")
        click("attach-another")
        click("attach-item-2")
        click("attach-field-option.B")
        click("attach-confirm")
        onNodeWithTag("reader-attached").assertExists()
        onNodeWithTag("selection-panel").assertDoesNotExist()
        val images = review.items.first { it.id == 2 }.images
        assertEquals(setOf("option.B"), images.keys)
        assertEquals(1, images.getValue("option.B").jsonArray.size)
    }

    @Test
    fun aRefusalStaysInTheDialogAndCancellingKeepsTheCut() = runComposeUiTest {
        cutAndAttach()
        click("attach-item-3")
        click("attach-field-back")
        click("attach-confirm")
        onNodeWithTag("attach-problem").assertTextContains("não pode ficar vazia", substring = true)
        click("attach-cancel")
        onNodeWithTag("cut-attach").assertExists()
        onNodeWithTag("reader-attached").assertDoesNotExist()
    }

    @Test
    fun escClosesTheDialogThatAttachesACut() = runComposeUiTest {
        cutAndAttach()
        escCloses("attach-cancel")
        onNodeWithTag("cut-attach").assertExists()
    }

    @Test
    fun withoutItemsThereIsNothingToReceiveThePicture() = runComposeUiTest {
        catalog = emptyList()
        cutAndAttach()
        onNodeWithText("Ainda não há itens para receber a imagem.").assertExists()
    }
}

private fun listed(id: Int, front: String) = ItemInfo(
    id, "card", "qa", front, "", "approved", null, null, null, null, false, "2026-03-10T15:00:00.000Z", "manual",
    "", null, false,
)
