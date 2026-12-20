/*
 * Filename: MultiImportTest.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.ui.app.BibliotecaModel
import com.luk3rr.mind.ui.app.PickedItem
import com.luk3rr.mind.ui.app.RepeatedChoice
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun item(name: String, log: MutableList<String>? = null) = PickedItem(name) {
    log?.add("read:$name")
    "x".encodeToByteArray()
}

@OptIn(ExperimentalTestApi::class)
class MultiImportTest {

    private fun model(): Triple<BibliotecaModel, ScriptedLibrary, ScriptedMaterials> {
        val library = ScriptedLibrary(mutableListOf(material(1, "Biologia celular", AnalysisState.DONE)))
        val materials = ScriptedMaterials(library)
        val core = ScriptedCore(ScriptedStudy(cards(1)), library = library, materials = materials)
        return Triple(BibliotecaModel(core, 1), library, materials)
    }

    @Test
    fun severalFilesAreAddedAtOnceAndTheSummaryCountsThem() = runTest {
        val (model, library, materials) = model()
        model.load()
        model.addFiles(listOf(item("Aula 1.pdf"), item("Aula 2.pdf"), item("Aula 3.md")))
        assertEquals(listOf("Aula 1.pdf", "Aula 2.pdf", "Aula 3.md"), materials.files)
        assertEquals("3 arquivos adicionados e sendo lidos.", model.addNotice)
        assertTrue(model.addFailures.isEmpty())
        assertEquals(4, library.materials.size)
        assertFalse(model.adding)
    }

    @Test
    fun filesAreReadOneAtATimeSoOnlyOneIsInMemory() = runTest {
        val (model, _, materials) = model()
        model.load()
        val seen = mutableListOf<Int>()
        val items = listOf("A.pdf", "B.pdf", "C.pdf").map { name ->
            PickedItem(name) {
                seen += materials.files.size
                "x".encodeToByteArray()
            }
        }
        model.addFiles(items)
        // Each read happens after the file before it was already handed over.
        assertEquals(listOf(0, 1, 2), seen)
    }

    @Test
    fun aNameThatIsAlreadyInTheLibraryIsAskedAboutBeforeAnythingIsAdded() = runTest {
        val (model, _, materials) = model()
        model.load()
        model.addFiles(listOf(item("Biologia celular.pdf"), item("Nova.pdf")))
        val pending = assertNotNull(model.pendingAdd)
        assertEquals(listOf("Biologia celular.pdf"), pending.repeated)
        assertTrue(materials.files.isEmpty())
        model.decide(RepeatedChoice.CANCEL)
        assertNull(model.pendingAdd)
        assertTrue(materials.files.isEmpty())
    }

    @Test
    fun skippingTheRepeatedAddsTheOthersAndSaysHowManyWereSkipped() = runTest {
        val (model, _, materials) = model()
        model.load()
        model.addFiles(listOf(item("biologia celular.PDF"), item("Nova.pdf")))
        model.decide(RepeatedChoice.SKIP)
        assertEquals(listOf("Nova.pdf"), materials.files)
        assertEquals("\"Nova.pdf\" foi adicionado e está sendo lido. 1 pulado por já existir.", model.addNotice)
    }

    @Test
    fun addingTheRepeatedAnywayAddsEveryFile() = runTest {
        val (model, _, materials) = model()
        model.load()
        model.addFiles(listOf(item("Biologia celular.pdf"), item("Nova.pdf")))
        model.decide(RepeatedChoice.ADD_ALL)
        assertEquals(listOf("Biologia celular.pdf", "Nova.pdf"), materials.files)
    }

    @Test
    fun theSameNameTwiceInOneChoiceCountsAsRepeated() = runTest {
        val (model, _, materials) = model()
        model.load()
        model.addFiles(listOf(item("Aula.pdf"), item("Aula.pdf")))
        assertEquals(listOf("Aula.pdf"), assertNotNull(model.pendingAdd).repeated)
        model.decide(RepeatedChoice.SKIP)
        assertEquals(listOf("Aula.pdf"), materials.files)
    }

    @Test
    fun aFileThatCannotBeReadIsListedAndTheOthersStillGoIn() = runTest {
        val (model, _, materials) = model()
        model.load()
        val broken = PickedItem("Quebrado.pdf") { error("disk") }
        model.addFiles(listOf(item("Boa.pdf"), broken, item("Outra.pdf")))
        assertEquals(listOf("Boa.pdf", "Outra.pdf"), materials.files)
        assertEquals(listOf("Quebrado.pdf — não foi possível ler o arquivo."), model.addFailures)
        assertEquals("2 arquivos adicionados e sendo lidos.", model.addNotice)
    }

    @Test
    fun everyRefusedFileIsListedWithItsReason() = runTest {
        val (model, _, materials) = model()
        model.load()
        materials.refusal = "Formato '.exe' não suportado."
        model.addFiles(listOf(item("a.exe"), item("b.exe")))
        assertEquals(
            listOf("a.exe — Formato '.exe' não suportado.", "b.exe — Formato '.exe' não suportado."),
            model.addFailures,
        )
        assertNull(model.addNotice)
    }

    @Test
    fun theDialogOfRepeatedFilesDecidesInTheScreen() = runComposeUiTest {
        val library = ScriptedLibrary(mutableListOf(material(1, "Biologia celular", AnalysisState.DONE)))
        val materials = ScriptedMaterials(library)
        show(
            ScriptedCore(ScriptedStudy(cards(1)), library = library, materials = materials),
            pickFiles = { listOf(item("Biologia celular.pdf"), item("Nova.pdf"), item("Outra.pdf")) },
        )
        goTo(Section.BIBLIOTECA)
        onNodeWithTag("library-add").performClick()
        waitForIdle()
        onNodeWithTag("repeated-dialog").assertIsDisplayed()
        assertTrue(materials.files.isEmpty())
        onNodeWithTag("repeated-skip").performClick()
        waitForIdle()
        assertEquals(listOf("Nova.pdf", "Outra.pdf"), materials.files)
        onNodeWithTag("library-add-notice").assertTextContains("2 arquivos adicionados", substring = true)
        onNodeWithTag("library-add-notice").assertTextContains("1 pulado", substring = true)
    }
}
