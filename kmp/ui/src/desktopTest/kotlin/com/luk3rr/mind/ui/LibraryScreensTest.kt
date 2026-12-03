/*
 * Filename: LibraryScreensTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.luk3rr.mind.core.contract.AnalysisInfo
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.ChunkInfo
import com.luk3rr.mind.core.contract.ChunkRole
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.SearchHit
import com.luk3rr.mind.core.contract.SubjectInfo
import com.luk3rr.mind.core.contract.SubjectSource
import com.luk3rr.mind.ui.app.BibliotecaModel
import com.luk3rr.mind.ui.app.PickedFile
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal fun material(
    id: Int,
    title: String,
    state: AnalysisState = AnalysisState.NONE,
    status: String = "indexed",
    chunks: Int = 4,
    pretest: Int? = null,
) = MaterialView(
    id, title, "pdf", "$title.pdf", status, null, null, null, null, null, null, "2026-03-10T15:00:00.000Z", null,
    SubjectInfo(title, SubjectSource.TITLE, null, null),
    AnalysisInfo(state, null, null, null, null),
    null, chunks, pretest,
)

internal fun chunk(id: Int, ordinal: Int, role: ChunkRole? = ChunkRole.CONCEPT, starts: Boolean? = true) =
    ChunkInfo(id, 1, ordinal, ordinal, "Seção", "Texto do trecho $ordinal", role, starts, ordinal)

internal fun library() = ScriptedLibrary(
    materials = mutableListOf(
        material(1, "Biologia celular", AnalysisState.DONE, pretest = 3),
        material(2, "Notas de geologia", chunks = 1),
        material(3, "Arquivo corrompido", status = "failed", chunks = 0),
    ),
    chunks = mutableMapOf(
        1 to mutableListOf(
            chunk(11, 1),
            chunk(12, 2, ChunkRole.EXAMPLE, false),
            chunk(13, 3, ChunkRole.EXAM_QUESTION),
            chunk(14, 4, null, null),
            chunk(15, 5),
        ),
        2 to mutableListOf(chunk(21, 1, null, null)),
    ),
    hits = listOf(SearchHit(13, 1, "Biologia celular", 3, "A célula", "Texto do trecho 3", 1.9)),
)

@Suppress("TooManyFunctions")
@OptIn(ExperimentalTestApi::class)
class LibraryScreensTest {
    private fun androidx.compose.ui.test.ComposeUiTest.open(library: ScriptedLibrary, readOnly: Boolean = false) {
        show(ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, library = library))
        onNodeWithText("Biblioteca").performClick()
        waitForIdle()
    }

    @Test
    fun theOriginalFileIsOpenedAndARefusalIsToldToThePerson() = runComposeUiTest {
        val library = library()
        open(library)
        onNodeWithTag("original-1").performScrollTo().performClick()
        waitForIdle()
        assertTrue("original:1" in library.calls)
        library.openRefusal = "Nenhum programa abre este arquivo."
        onNodeWithTag("original-1").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Nenhum programa abre este arquivo.").assertExists()
    }

    @Test
    fun theMenuHasTheLibraryAndItListsTheMaterialsWithWhereEachIs() = runComposeUiTest {
        open(library())
        onNodeWithText("Biologia celular").assertIsDisplayed()
        onNodeWithText("PDF · 4 trechos · Pronto").assertIsDisplayed()
        onNodeWithText("Disciplina: Biologia celular · Analisado").assertIsDisplayed()
        onNodeWithText("3 questões novas para o pré-teste").assertIsDisplayed()
        // The third card may be below the fold: how tall the others are depends on the fonts of the system.
        onNodeWithText("PDF · 0 trechos · Falhou: não foi possível ler o arquivo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aLibraryWithNothingSaysWhereTheMaterialsComeFrom() = runComposeUiTest {
        open(ScriptedLibrary())
        onNodeWithTag("library-empty").assertIsDisplayed()
    }

    @Test
    fun aFileIsAddedAsAMaterialAndAnUnsupportedOneIsRefusedWithTheReason() = runComposeUiTest {
        val library = ScriptedLibrary()
        val materials = ScriptedMaterials(library)
        show(
            ScriptedCore(ScriptedStudy(cards(1)), library = library, materials = materials),
            pickFile = { PickedFile("Aula 1.md", "# T\ntexto".encodeToByteArray()) },
        )
        onNodeWithText("Biblioteca").performClick()
        onNodeWithText("Adicionar arquivo (PDF, Word, Markdown ou texto)").assertIsDisplayed()
        onNodeWithTag("library-add").performClick()
        waitForIdle()
        assertEquals(listOf("Aula 1.md"), materials.files)
        onNodeWithTag("library-add-notice").assertTextContains("Aula 1.md", substring = true)
        onNodeWithText("Aula 1").assertIsDisplayed()
        materials.refusal = "Formato '.exe' não suportado."
        onNodeWithTag("library-add").performClick()
        waitForIdle()
        onNodeWithTag("library-add-notice").assertTextContains("não suportado", substring = true)
    }

    @Test
    fun aMaterialWithoutAnalysisIsAnalyzedOnRequestAndARefusalIsExplained() = runComposeUiTest {
        val library = library()
        val materials = ScriptedMaterials(library, "Nenhuma chave configurada.")
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library, materials = materials))
        onNodeWithText("Biblioteca").performClick()
        waitForIdle()
        onNodeWithTag("analyze-1").assertDoesNotExist()
        onNodeWithTag("analyze-3").assertDoesNotExist()
        onNodeWithTag("analyze-2").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Nenhuma chave configurada.").assertExists()
        materials.refusal = null
        onNodeWithTag("analyze-2").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("analyze-2").assertDoesNotExist()
        assertEquals(listOf(2, 2), materials.analyzed)
    }

    @Test
    fun theListIsAskedAgainWhileAMaterialIsAnalyzedAndOnceMoreAfterItIsRead() = runTest {
        val library = ScriptedLibrary(mutableListOf(material(1, "Aula", status = "importing")))
        val model = BibliotecaModel(ScriptedCore(ScriptedStudy(cards(1)), library = library), 1)
        model.load()
        assertTrue(model.working)
        library.materials[0] = material(1, "Aula")
        model.load()
        assertTrue(model.working)
        model.load()
        assertFalse(model.working)
        library.materials[0] = material(1, "Aula", AnalysisState.ANALYZING)
        model.load()
        assertTrue(model.working)
    }

    @Test
    fun aWebPageIsAddedByItsAddressAndABadOneIsExplained() = runComposeUiTest {
        val library = ScriptedLibrary()
        val materials = ScriptedMaterials(library)
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library, materials = materials))
        onNodeWithText("Biblioteca").performClick()
        onNodeWithTag("library-add-page").performClick()
        onNodeWithTag("material-text").performTextReplacement("exemplo")
        onNodeWithTag("material-confirm").performClick()
        waitForIdle()
        onNodeWithText("Use um endereço http.").assertIsDisplayed()
        onNodeWithTag("material-text").performTextReplacement("https://exemplo.com/a")
        onNodeWithTag("material-confirm").performClick()
        waitForIdle()
        onNodeWithTag("library-add-notice").assertTextContains("exemplo.com", substring = true)
        assertEquals(listOf("exemplo", "https://exemplo.com/a"), materials.pages)
    }

    @Test
    fun renamingNeedsAName() = runComposeUiTest {
        val library = library()
        open(library)
        onNodeWithTag("rename-2").performScrollTo().performClick()
        onNodeWithTag("material-text").performTextReplacement("  ")
        onNodeWithTag("material-confirm").performClick()
        waitForIdle()
        onNodeWithText("Informe um nome.").assertIsDisplayed()
        onNodeWithTag("material-text").performTextReplacement("Geologia geral")
        onNodeWithTag("material-confirm").performClick()
        waitForIdle()
        onNodeWithText("Geologia geral").assertIsDisplayed()
        assertTrue("rename:2:Geologia geral" in library.calls)
    }

    @Test
    fun theSubjectIsNamedByThePerson() = runComposeUiTest {
        val library = library()
        open(library)
        onNodeWithTag("subject-2").performScrollTo().performClick()
        onNodeWithTag("material-text").performTextReplacement("Geologia")
        onNodeWithTag("material-confirm").performClick()
        waitForIdle()
        onNodeWithText("Disciplina: Geologia · Não analisado").assertIsDisplayed()
    }

    @Test
    fun deletingAsksFirstAndRemovesTheMaterial() = runComposeUiTest {
        val library = library()
        open(library)
        onNodeWithTag("delete-material-2").performScrollTo().performClick()
        assertTrue(library.calls.none { it.startsWith("delete") })
        onNodeWithTag("material-confirm").performClick()
        waitForIdle()
        assertEquals(listOf(1, 3), library.materials.map { it.id })
    }

    @Test
    fun withoutPermissionToWriteTheChangesAreOff() = runComposeUiTest {
        open(library(), readOnly = true)
        onNodeWithTag("rename-1").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("delete-material-1").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun theChunksOpenInPagesAndTheRoleFilterNarrowsThem() = runComposeUiTest {
        val library = library()
        open(library)
        onNodeWithTag("chunks-1").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("5 trechos · mostrando 1 a 2").assertIsDisplayed()
        onNodeWithTag("chunks-next").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("5 trechos · mostrando 3 a 4").assertIsDisplayed()
        onNodeWithTag("role-filter-concept").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("2 trechos · mostrando 1 a 2").assertIsDisplayed()
        assertTrue(library.calls.any { it.endsWith(":concept") })
    }

    @Test
    fun aMaterialThatWasNotAnalyzedCannotHaveItsRolesCorrected() = runComposeUiTest {
        open(library())
        onNodeWithTag("chunks-2").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("not-analyzed").assertIsDisplayed()
        onNodeWithTag("role-21").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun theRoleAndTheStartOfAUnitAreCorrectedChunkByChunk() = runComposeUiTest {
        val library = library()
        open(library)
        onNodeWithTag("chunks-1").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("role-11").performScrollTo().performClick()
        onNodeWithTag("role-11-example").performClick()
        waitForIdle()
        onNodeWithTag("unit-12").performScrollTo().performClick()
        waitForIdle()
        assertTrue("label:11:EXAMPLE:null" in library.calls)
        assertTrue("label:12:null:true" in library.calls)
        onNodeWithTag("role-11").assertTextContains("Papel: Exemplo")
    }

    @Test
    fun theSearchShowsTheHitsAndOpensTheChunkInItsMaterial() = runComposeUiTest {
        val library = library()
        open(library)
        onNodeWithTag("library-query").performTextReplacement("célula")
        onNodeWithTag("library-search").performClick()
        waitForIdle()
        onNodeWithText("Resultados para \"célula\"").assertIsDisplayed()
        onNodeWithText("Biologia celular · página 3 · A célula").assertIsDisplayed()
        onNodeWithTag("open-hit-13").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("5 trechos · mostrando 3 a 4").assertIsDisplayed()
        assertTrue(library.calls.any { it == "chunks:1:0:13:null" })
    }

    @Test
    fun aSearchWithNoHitsSaysSo() = runComposeUiTest {
        val library = library().also { it.hits = emptyList() }
        open(library)
        onNodeWithTag("library-query").performTextReplacement("nada")
        onNodeWithTag("library-search").performClick()
        waitForIdle()
        onNodeWithTag("no-hits").assertIsDisplayed()
    }
}
