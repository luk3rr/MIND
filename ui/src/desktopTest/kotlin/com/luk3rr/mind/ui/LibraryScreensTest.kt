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
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.luk3rr.mind.core.contract.AnalysisInfo
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.ChunkInfo
import com.luk3rr.mind.core.contract.ChunkRole
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.SearchHit
import com.luk3rr.mind.core.contract.SubjectInfo
import com.luk3rr.mind.core.contract.SubjectSource
import com.luk3rr.mind.ui.app.BibliotecaModel
import com.luk3rr.mind.ui.app.PickedItem
import com.luk3rr.mind.ui.app.QuickSwitch
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// A window wide enough for every column of the table beside the panel of folders.
private const val WIDE = 1800
private const val TALL = 1200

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
        goTo(Section.BIBLIOTECA)
        waitForIdle()
    }

    @Test
    fun theOriginalFileIsOpenedAndARefusalIsToldToThePerson() = runComposeUiTest {
        val library = library()
        open(library)
        chooseFromMenu("more-material-1", "original-1")
        waitForIdle()
        assertTrue("original:1" in library.calls)
        library.openRefusal = "Nenhum programa abre este arquivo."
        chooseFromMenu("more-material-1", "original-1")
        waitForIdle()
        onNodeWithText("Nenhum programa abre este arquivo.").assertExists()
    }

    @Test
    fun theMenuHasTheLibraryAndItListsTheMaterialsWithWhereEachIs() = runDesktopComposeUiTest(WIDE, TALL) {
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library()), WIDE)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithText("Biologia celular").assertIsDisplayed()
        onNodeWithTag("state-3", useUnmergedTree = true).assertExists()
        onNodeWithTag("state-1", useUnmergedTree = true).assertDoesNotExist()
        chooseFromMenu("more-material-1", "details-1")
        onNodeWithText("Pronto").assertIsDisplayed()
        onNodeWithText("4").assertIsDisplayed()
        onNodeWithText("Analisado").assertIsDisplayed()
        onNodeWithText("3 questões novas para o pré-teste").assertIsDisplayed()
        onNodeWithTag("details-close").performClick()
        chooseFromMenu("more-material-3", "details-3")
        onNodeWithText("Falhou: não foi possível ler o arquivo").assertIsDisplayed()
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
            pickFiles = { listOf(PickedItem("Aula 1.md") { "# T\ntexto".encodeToByteArray() }) },
        )
        goTo(Section.BIBLIOTECA)
        onNodeWithText("Adicionar arquivos (PDF, Word, Markdown ou texto)").assertIsDisplayed()
        onNodeWithTag("library-add").performClick()
        waitForIdle()
        assertEquals(listOf("Aula 1.md"), materials.files)
        onNodeWithTag("library-add-notice").assertTextContains("Aula 1.md", substring = true)
        onNodeWithText("Aula 1").assertIsDisplayed()
        materials.refusal = "Formato '.exe' não suportado."
        onNodeWithTag("library-add").performClick()
        waitForIdle()
        onNodeWithTag("library-add-failures").assertTextContains("não suportado", substring = true)
    }

    @Test
    fun aMaterialWithoutAnalysisIsAnalyzedOnRequestAndARefusalIsExplained() = runComposeUiTest {
        val library = library()
        val materials = ScriptedMaterials(library, "Nenhuma chave configurada.")
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library, materials = materials))
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        // An analyzed material and a failed one are not offered the analysis.
        for (id in listOf(1, 3)) {
            onNodeWithTag("more-material-$id").performScrollTo().performClick()
            onNodeWithTag("analyze-$id").assertDoesNotExist()
            onNodeWithTag("rename-$id").performClick()
            onNodeWithText("Cancelar").performClick()
            waitForIdle()
        }
        chooseFromMenu("more-material-2", "analyze-2")
        waitForIdle()
        onNodeWithText("Nenhuma chave configurada.").assertExists()
        materials.refusal = null
        chooseFromMenu("more-material-2", "analyze-2")
        waitForIdle()
        onNodeWithTag("more-material-2").performScrollTo().performClick()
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
    fun aPdfSaysWhereTheReadingStoppedAsABookDoes() = runComposeUiTest {
        val read = material(1, "Lido").copy(pageCount = 12, lastPage = 5)
        val fresh = material(2, "Novo").copy(pageCount = 8)
        val text = material(3, "Notas").copy(kind = "text")
        open(ScriptedLibrary(mutableListOf(read, fresh, text)))
        onNodeWithTag("material-progress-1", useUnmergedTree = true).assertTextEquals("Página 5 de 12")
        onNodeWithTag("material-progress-2", useUnmergedTree = true).assertTextEquals("8 páginas")
        onNodeWithTag("material-progress-3", useUnmergedTree = true).assertDoesNotExist()
        chooseFromMenu("more-material-1", "details-1")
        onNodeWithText("Progresso").assertExists()
    }

    @Test
    fun aPageRememberedByTheReaderShowsInTheListAtOnce() = runTest {
        val library = ScriptedLibrary(mutableListOf(material(1, "Aula").copy(pageCount = 12)))
        val model = BibliotecaModel(ScriptedCore(ScriptedStudy(cards(1)), library = library), 1)
        model.load()
        model.placed(1, 7)
        assertEquals(7, model.materials.single().lastPage)
    }

    @Test
    fun aWebPageIsAddedByItsAddressAndABadOneIsExplained() = runComposeUiTest {
        val library = ScriptedLibrary()
        val materials = ScriptedMaterials(library)
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library, materials = materials))
        goTo(Section.BIBLIOTECA)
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
    fun escClosesTheMenuAndEachDialogOfAMaterial() = runComposeUiTest {
        open(library())
        onNodeWithTag("library-add-page").performClick()
        escCloses("material-text")
        onNodeWithTag("more-material-1").performClick()
        escCloses("details-1")
        val dialogs = listOf(
            "details-1" to "details-close",
            "rename-1" to "material-confirm",
            "subject-1" to "material-confirm",
            "delete-material-1" to "material-confirm",
            "tags-menu-1" to "tags-done",
        )
        for ((action, dialog) in dialogs) {
            chooseFromMenu("more-material-1", action)
            escCloses(dialog)
        }
    }

    @Test
    fun escClosesTheGoToDialog() = runComposeUiTest {
        val switch = QuickSwitch()
        show(ScriptedCore(ScriptedStudy(cards(1))), quickSwitch = switch)
        runOnIdle { switch.show() }
        escCloses("switch-query")
    }

    @Test
    fun renamingNeedsAName() = runComposeUiTest {
        val library = library()
        open(library)
        chooseFromMenu("more-material-2", "rename-2")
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
        chooseFromMenu("more-material-2", "subject-2")
        onNodeWithTag("material-text").performTextReplacement("Geologia")
        onNodeWithTag("material-confirm").performClick()
        waitForIdle()
        chooseFromMenu("more-material-2", "details-2")
        onNodeWithText("Geologia").assertIsDisplayed()
    }

    @Test
    fun deletingAsksFirstAndRemovesTheMaterial() = runComposeUiTest {
        val library = library()
        open(library)
        chooseFromMenu("more-material-2", "delete-material-2")
        assertTrue(library.calls.none { it.startsWith("delete") })
        onNodeWithTag("material-confirm").performClick()
        waitForIdle()
        assertEquals(listOf(1, 3), library.materials.map { it.id })
    }

    @Test
    fun withoutPermissionToWriteTheChangesAreOff() = runComposeUiTest {
        open(library(), readOnly = true)
        onNodeWithTag("more-material-1").performScrollTo().performClick()
        onNodeWithTag("rename-1").assertIsNotEnabled()
        onNodeWithTag("delete-material-1").assertIsNotEnabled()
    }

    @Test
    fun theChunksOpenInPagesAndTheRoleFilterNarrowsThem() = runComposeUiTest {
        val library = library()
        open(library)
        chooseFromMenu("more-material-1", "chunks-1")
        waitForIdle()
        onNodeWithTag("chunks-range").performScrollTo().assertTextEquals("1–2 de 5")
        onNodeWithTag("chunks-next").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("chunks-range").performScrollTo().assertTextEquals("3–4 de 5")
        chooseFromMenu("role-filter", "role-filter-concept")
        waitForIdle()
        onNodeWithTag("chunk-range").performScrollTo().assertTextEquals("2 trechos")
        assertTrue(library.calls.any { it.endsWith(":concept") })
    }

    @Test
    fun aMaterialThatWasNotAnalyzedCannotHaveItsRolesCorrected() = runComposeUiTest {
        open(library())
        chooseFromMenu("more-material-2", "chunks-2")
        waitForIdle()
        onNodeWithTag("not-analyzed").assertIsDisplayed()
        onNodeWithTag("role-21").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun theRoleAndTheStartOfAUnitAreCorrectedChunkByChunk() = runComposeUiTest {
        val library = library()
        open(library)
        chooseFromMenu("more-material-1", "chunks-1")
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
        onNodeWithTag("chunks-range").performScrollTo().assertTextEquals("3–4 de 5")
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
