/*
 * Filename: GerarScreenTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.DiscardNote
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.text.fineDollars
import com.luk3rr.mind.ui.app.pagesText
import com.luk3rr.mind.ui.app.reasonText
import com.luk3rr.mind.ui.app.shortfallText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PAUSE_MS = 400L
private const val POLL_MS = 1100L
private const val WINDOW_HEIGHT = 2000f
private const val MIN_CONTROL_PX = 24f

@Suppress("TooManyFunctions")
@OptIn(ExperimentalTestApi::class)
class GerarScreenTest {
    private val review = ScriptedReview()
    private val generation = ScriptedGeneration(review)
    private val library = library()
    private val materials = ScriptedMaterials(library)

    private fun ComposeUiTest.settle() {
        waitForIdle()
        mainClock.advanceTimeBy(PAUSE_MS)
        waitForIdle()
    }

    private fun ComposeUiTest.open(readOnly: Boolean = false, section: String = "Gerar") {
        show(
            ScriptedCore(
                ScriptedStudy(cards(1)),
                readOnly = readOnly,
                library = library,
                materials = materials,
                review = review,
                generation = generation,
                topics = ScriptedTopics("Membranas", "Mitose"),
            ),
        )
        onNodeWithText(section).performClick()
        settle()
    }

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        settle()
    }

    private fun ComposeUiTest.type(tag: String, text: String) {
        onNodeWithTag(tag).performScrollTo().performTextReplacement(text)
        settle()
    }

    private fun ComposeUiTest.shows(tag: String, text: String) {
        // A row that opens reads as one thing; what is written inside it is found in the unmerged tree.
        onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().assertTextContains(text, substring = true)
    }

    /** Where the two blocks of the form and the recent generations sit in a window [width] dp wide. */
    private fun layoutAt(width: Int, check: (output: Rect, pages: Rect, runs: Rect, button: Rect) -> Unit) =
        runSkikoComposeUiTest(Size(width.toFloat(), WINDOW_HEIGHT)) {
            review.runs += run(1)
            show(
                ScriptedCore(
                    ScriptedStudy(cards(1)),
                    library = library,
                    materials = materials,
                    review = review,
                    generation = generation,
                ),
                width,
            )
            onNodeWithText("Gerar").performClick()
            settle()
            fun at(tag: String) = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            // Halves made equal in height must not squash what wraps inside them.
            assertTrue(at("generate-quantity-more").height >= MIN_CONTROL_PX, "the quantity keeps its height")
            check(at("generate-kind-card"), at("generate-pageFrom"), at("generation-status-1"), at("generate-start"))
        }

    @Test
    fun aVeryWideWindowPutsTheRecentGenerationsBesideTheForm() = layoutAt(1900) { output, pages, runs, button ->
        assertTrue(output.left > pages.right, "the two blocks sit side by side")
        assertTrue(runs.left > button.right, "the generations are beside the form")
    }

    @Test
    fun aWideWindowPutsTheBlocksSideBySideAndTheGenerationsBelow() = layoutAt(1300) { output, pages, runs, button ->
        assertTrue(output.left > pages.right, "the two blocks sit side by side")
        assertTrue(runs.top < button.top && runs.left < button.right, "the button stays under what scrolls")
    }

    @Test
    fun aNarrowWindowKeepsOneColumn() = layoutAt(800) { output, pages, runs, button ->
        assertTrue(output.top > pages.bottom, "the blocks are stacked")
        assertTrue(runs.top > button.bottom, "the generations come after the button")
    }

    @Test
    fun withoutAnIndexedMaterialItSendsToTheLibrary() = runComposeUiTest {
        library.materials.clear()
        open()
        onNodeWithTag("generate-empty").assertIsDisplayed()
        click("generate-library")
        onNodeWithTag("library-query").assertExists()
    }

    @Test
    fun theFormShowsTheCostAndStartsAGenerationThatIsFollowed() = runComposeUiTest {
        open()
        shows("generate-estimate", "US$ 0,0123")
        type("generate-pageFrom", "2a")
        type("generate-pageTo", "5")
        type("generate-quantity", "12")
        click("generate-extras")
        type("generate-topic", "mem")
        click("generate-topic-1")
        type("generate-instructions", "só aplicação")
        click("generate-variations")
        click("generate-start")
        val asked = generation.started.single()
        assertEquals(listOf(1, 2, 5, 12), listOf(asked.materialId, asked.pageFrom, asked.pageTo, asked.quantity))
        assertEquals(listOf("qa", "card", "Membranas", "só aplicação"), asked.texts())
        assertEquals(true, asked.variations)
        shows("generation-status-1", "Na fila")
        review.runs[0] = review.runs[0].copy(status = "done", generated = 10)
        mainClock.advanceTimeBy(POLL_MS)
        waitForIdle()
        shows("generation-status-1", "Concluída")
        onCell("generation-1", "10/10").assertExists()
    }

    private fun com.luk3rr.mind.core.contract.GenerationRequest.texts() = listOf(subtype, kind, topicName, instructions)

    @Test
    fun questionsStartWithTheFirstProfileAndTheTypeCanBeChosen() = runComposeUiTest {
        open()
        click("generate-kind-question")
        assertEquals("certo_errado", generation.estimated.last().subtype)
        click("generate-type-3")
        click("generate-start")
        assertEquals("calculation_4", generation.started.single().subtype)
        onNodeWithText("Gerar questões").assertExists()
    }

    @Test
    fun aMaterialNeverAnalyzedIsAskedToBeAnalyzedOnce() = runComposeUiTest {
        open()
        click("generate-material")
        onNodeWithTag("generate-material-1").performClick()
        settle()
        assertEquals(listOf(2), materials.analyzed)
        onNodeWithTag("generate-fallback").assertDoesNotExist()
    }

    @Test
    fun theMaterialsOfferedFollowTheTagsChosen() = runComposeUiTest {
        library.replace(
            library.materials.map {
                if (it.id == 1) it.copy(tags = listOf("prova")) else it.copy(tags = listOf("resumo"))
            },
        )
        open()
        click("generate-material")
        onNodeWithTag("generate-material-1").assertExists()
        onNodeWithTag("generate-material-1").performClick()
        settle()
        click("filter-tag-1")
        click("generate-material")
        onNodeWithTag("generate-material-0").assertExists()
        onNodeWithTag("generate-material-1").assertDoesNotExist()
        onNodeWithTag("generate-material-0").performClick()
        settle()
        click("filter-tag-0")
        onNodeWithTag("generate-no-candidates").assertExists()
        click("filter-clear")
        onNodeWithTag("generate-no-candidates").assertDoesNotExist()
    }

    @Test
    fun theSubjectCanBeChangedAndTheAnalysisNoticeIsShownWithoutOne() = runComposeUiTest {
        materials.refusal = "Sem chave."
        library.materials[0] = material(1, "Biologia celular", AnalysisState.NONE)
        open()
        onNodeWithTag("generate-fallback").performScrollTo().assertIsDisplayed()
        click("generate-subject-change")
        onNodeWithTag("generate-subject-text").performTextReplacement("Citologia")
        onNodeWithTag("generate-subject-confirm").performClick()
        settle()
        assertTrue(library.calls.any { it.contains("Citologia") })
        assertEquals(listOf(1), materials.analyzed)
    }

    @Test
    fun escClosesTheDialogOfTheSubject() = runComposeUiTest {
        open()
        click("generate-subject-change")
        escCloses("generate-subject-confirm")
    }

    @Test
    fun theOptionalFieldsAreFoldedAndTheHelpOpensWithATouch() = runComposeUiTest {
        open()
        onNodeWithTag("generate-instructions").assertDoesNotExist()
        onNodeWithText("Em branco usa o material inteiro", substring = true).assertDoesNotExist()
        click("generate-pages-help")
        onNodeWithText("Em branco usa o material inteiro", substring = true).assertExists()
    }

    @Test
    fun theQuantityGoesUpAndDownByOne() = runComposeUiTest {
        open()
        click("generate-quantity-more")
        assertEquals(21, generation.estimated.last().quantity)
        click("generate-quantity-less")
        assertEquals(20, generation.estimated.last().quantity)
    }

    @Test
    fun whatCannotBeSentIsSaidNextToTheField() = runComposeUiTest {
        open()
        type("generate-quantity", "")
        type("generate-pageFrom", "0")
        click("generate-start")
        shows("generate-error-quantity", "Peça de 1 a 60 cards.")
        shows("generate-error-pageFrom", "começam em 1")
        assertTrue(generation.started.isEmpty())
    }

    @Test
    fun theRefusalOfTheCoreGoesToTheFieldOrAboveTheForm() = runComposeUiTest {
        generation.refusal = listOf(FieldError("variations", "Ainda não há itens aprovados."))
        open()
        click("generate-start")
        shows("generate-error-variations", "itens aprovados")
        onNodeWithTag("generate-error").assertDoesNotExist()
        generation.refusal = listOf(FieldError("subtype", "Tipo desconhecido."))
        click("generate-start")
        shows("generate-error", "Pedido de geração inválido.")
    }

    @Test
    fun aMaterialOfQuestionsOnlyIsAnnounced() = runComposeUiTest {
        generation.estimate = generation.estimate.copy(estimatedUsd = null, onlyQuestions = true)
        open()
        onNodeWithTag("generate-only-questions").performScrollTo().assertIsDisplayed()
        shows("generate-estimate", "indisponível")
    }

    @Test
    fun aGenerationThatMadeLessExplainsWhyAndOpensTheReview() = runComposeUiTest {
        review.runs += run(1).copy(
            generated = 6,
            discardedInvalid = 2,
            discardedUnsupported = 1,
            rounds = 2,
            discardLog = listOf(DiscardNote("unsupported: não está no texto", "Pergunta ruim")),
        )
        review.items += reviewItem(1, "O que é uma célula?", "A unidade da vida.")
        open()
        shows("generation-notes-1", "2 inválidos (formato ou conta) · 1 reprovado pela revisão")
        click("generation-why-1")
        onNodeWithText("reprovado pela revisão: não está no texto — “Pergunta ruim”").assertExists()
        click("generation-review-1")
        onNodeWithText("O que é uma célula?").assertIsDisplayed()
    }

    @Test
    fun aRunningGenerationCanBeCancelled() = runComposeUiTest {
        review.runs += run(1, status = "running").copy(progress = 0.5)
        open()
        shows("generation-status-1", "Gerando (50%)")
        click("generation-cancel-1")
        assertEquals(listOf(1), generation.cancelled)
        shows("generation-status-1", "Cancelada")
    }

    @Test
    fun aTopicIsTrainedFromTheStatisticsAndTheTrainingCanBeLeft() = runComposeUiTest {
        open(section = "Estatísticas")
        click("train-2")
        onNodeWithTag("training-banner").assertIsDisplayed()
        click("generate-start")
        val asked = generation.started.single()
        assertEquals(2, asked.topicId)
        assertNull(asked.materialId)
        shows("generation-status-1", "Na fila")
        click("training-stop")
        onNodeWithTag("generate-material").assertExists()
    }

    @Test
    fun aFolderThatIsOnlyReadNeitherGeneratesNorAsksForAnalysis() = runComposeUiTest {
        library.materials[0] = material(1, "Biologia celular", AnalysisState.NONE)
        open(readOnly = true)
        onNodeWithTag("generate-start").performScrollTo().assertIsNotEnabled()
        assertTrue(materials.analyzed.isEmpty())
    }

    @Test
    fun theWordsOfARun() {
        assertEquals("US$ 1,0005", fineDollars(1.0005))
        assertEquals("pág. 3", pagesText(3, 3))
        assertEquals("págs. 3–5", pagesText(3, 5))
        assertEquals("a partir da pág. 3", pagesText(3, null))
        assertEquals("até a pág. 5", pagesText(null, 5))
        assertEquals("material inteiro", pagesText(null, null))
        assertEquals("citação curta demais", reasonText("quote_too_short"))
        assertEquals("fora do escopo da disciplina", reasonText("out_of_scope:"))
        assertEquals("novo_motivo", reasonText("novo_motivo"))
        assertEquals(
            "o material não tinha conteúdo da disciplina para 2 itens",
            shortfallText(run(1).copy(requested = 10, generated = 8)),
        )
        assertNull(shortfallText(run(1).copy(requested = 8, generated = 8)))
    }
}
