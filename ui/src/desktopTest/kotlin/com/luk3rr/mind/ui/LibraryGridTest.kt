/*
 * Filename: LibraryGridTest.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.luk3rr.mind.ui.app.Section
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WIDE = 1800
private const val TALL = 1200

/** The covers of the library: their menu, their details, the tag filter and marking several of them. */
private const val MANY = 300
private const val STRIDE = 10

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class LibraryGridTest {
    private fun taggedLibrary() = ScriptedLibrary(
        materials = mutableListOf(
            material(1, "Limites").copy(tags = listOf("lista", "prova")),
            material(2, "Derivadas").copy(tags = listOf("prova")),
            material(3, "Anotações soltas"),
        ),
    )

    private fun androidx.compose.ui.test.ComposeUiTest.open(
        readOnly: Boolean = false,
        width: Int = 1000,
    ): ScriptedTags {
        val core = ScriptedCore(ScriptedStudy(cards(1)), readOnly = readOnly, library = taggedLibrary())
        show(core, width)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        return core.tags as ScriptedTags
    }

    private fun androidx.compose.ui.test.ComposeUiTest.shown(vararg ids: Int) {
        listOf(1, 2, 3).forEach { id ->
            val node = onNodeWithTag("material-$id")
            if (id in ids) node.assertExists() else node.assertDoesNotExist()
        }
    }

    @Test
    fun everyMaterialIsInTheGridWithoutPagesAndOnlyTheOnesInSightAreDrawn() = runDesktopComposeUiTest(WIDE, TALL) {
        val many = ScriptedLibrary((1..MANY).map { material(it, "Apostila $it") }.toMutableList())
        show(ScriptedCore(ScriptedStudy(cards(1)), library = many), WIDE)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("list-next").assertDoesNotExist()
        onNodeWithTag("list-range").assertDoesNotExist()
        onNodeWithTag("material-$MANY").assertDoesNotExist()
        // A step smaller than a screen of covers: every one of them comes into sight on the way down.
        for (id in (1..MANY step STRIDE) + MANY) {
            onNodeWithTag("material-grid").performScrollToNode(hasTestTag("material-$id"))
        }
        onNodeWithTag("material-1").assertDoesNotExist()
        onNodeWithTag("material-top").performClick()
        waitForIdle()
        onNodeWithTag("material-1").assertExists()
        onNodeWithTag("select-start").performClick()
        onNodeWithTag("selection-all").performClick()
        onNodeWithTag("selection-count").assertTextContains("$MANY selecionados")
    }

    @Test
    fun aCoverThatCannotBeShownIsAskedForAgainDrawnAnew() = runComposeUiTest {
        val png = ByteArrayOutputStream().also {
            ImageIO.write(BufferedImage(3, 4, BufferedImage.TYPE_INT_RGB), "png", it)
        }.toByteArray()
        val library = taggedLibrary().apply { covers = { redraw -> if (redraw) png else "broken".toByteArray() } }
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library), 1000)
        goTo(Section.BIBLIOTECA)
        waitUntil { onAllNodesWithTag("material-cover-1", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun severalTagsNarrowTheCoversToTheMaterialsThatHaveAllOfThem() = runComposeUiTest {
        open()
        onNodeWithTag("filter-tag-1").performClick()
        waitForIdle()
        shown(1, 2)
        onNodeWithTag("filter-summary").assertTextContains("2 de 3 materiais", substring = true)
        onNodeWithTag("filter-tag-0").performClick()
        waitForIdle()
        shown(1)
        onNodeWithTag("filter-clear").performClick()
        waitForIdle()
        shown(1, 2, 3)
    }

    @Test
    fun aPdfIsMarkedAsReadFromItsMenuAndTheReadFilterNarrowsTheCovers() = runDesktopComposeUiTest(WIDE, TALL) {
        val library = taggedLibrary().apply {
            replace(listing().materials.map { it.copy(kind = if (it.id == 3) "text" else "pdf") })
        }
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library), WIDE)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("open-material-1").performMouseInput { rightClick() }
        onNodeWithTag("mark-read-1").performClick()
        waitForIdle()
        assertTrue("read:1:true" in library.calls)
        onNodeWithTag("state-1", useUnmergedTree = true).assertExists()
        onNodeWithTag("more-material-3").performClick()
        onNodeWithTag("mark-read-3").assertDoesNotExist()
        onNodeWithTag("details-3").performClick()
        onNodeWithTag("details-close").performClick()

        onNodeWithTag("materials-read").performClick()
        onNodeWithTag("materials-read-read").performClick()
        waitForIdle()
        shown(1)
        onNodeWithTag("materials-read").performClick()
        onNodeWithTag("materials-read-unread").performClick()
        waitForIdle()
        shown(2)
        onNodeWithTag("filter-clear").performClick()
        waitForIdle()
        shown(1, 2, 3)
    }

    @Test
    fun theMenuOpensWithTheRightButtonAndWithALongPress() = runDesktopComposeUiTest(WIDE, TALL) {
        open(width = WIDE)
        onNodeWithTag("details-1").assertDoesNotExist()
        onNodeWithTag("open-material-1").performMouseInput { rightClick() }
        waitForIdle()
        onNodeWithTag("details-1").performClick()
        onNodeWithTag("material-details").assertExists()
        onNodeWithTag("details-close").performClick()
        onNodeWithTag("open-material-2").performTouchInput { longClick() }
        waitForIdle()
        onNodeWithTag("details-2").assertExists()
    }

    @Test
    fun escClosesTheContextMenu() = runDesktopComposeUiTest(WIDE, TALL) {
        open(width = WIDE)
        onNodeWithTag("open-material-1").performMouseInput { rightClick() }
        escCloses("details-1")
    }

    @Test
    fun theDetailsHoldTheTagsAndTagsAreAddedFromTheMenu() = runDesktopComposeUiTest(WIDE, TALL) {
        val tags = open(width = WIDE)
        chooseFromMenu("more-material-3", "tags-menu-3")
        onNodeWithTag("material-new-tag").performTextReplacement("revisão")
        onNodeWithTag("material-add-tag").performClick()
        waitForIdle()
        assertTrue("tags:[3]:+[REVISÃO]:-[]" in tags.calls)
        onNodeWithTag("tags-done").performClick()
        waitForIdle()
        chooseFromMenu("more-material-3", "details-3")
        onNodeWithTag("tags-3").assertTextContains("#REVISÃO")
    }

    @Test
    fun markedMaterialsAreTaggedTogether() = runDesktopComposeUiTest(WIDE, TALL) {
        val tags = open(width = WIDE)
        onNodeWithTag("selection-bar").assertDoesNotExist()
        onNodeWithTag("select-start").performClick()
        onNodeWithTag("select-2").performClick()
        onNodeWithTag("open-material-3").performClick()
        onNodeWithTag("selection-count").assertTextContains("2 selecionados")
        onNodeWithTag("selection-tags").performClick()
        onNodeWithTag("material-new-tag").performTextReplacement("p2")
        onNodeWithTag("material-add-tag").performClick()
        waitForIdle()
        assertTrue("tags:[2, 3]:+[P2]:-[]" in tags.calls)
        onNodeWithTag("tags-done").performClick()
        onNodeWithTag("selection-clear").performClick()
        onNodeWithTag("selection-bar").assertDoesNotExist()
    }

    @Test
    fun aDeviceThatOnlyReadsCannotMarkOrTag() = runDesktopComposeUiTest(WIDE, TALL) {
        open(readOnly = true, width = WIDE)
        onNodeWithTag("select-start").assertDoesNotExist()
        onNodeWithTag("more-material-1").performClick()
        onNodeWithTag("details-1").assertExists()
        onNodeWithTag("tags-menu-1").assertIsNotEnabled()
        onNodeWithTag("delete-material-1").assertIsNotEnabled()
    }

    @Test
    fun markedMaterialsAreDeletedTogetherOnlyAfterTheYes() = runDesktopComposeUiTest(WIDE, TALL) {
        val library = taggedLibrary()
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library), WIDE)
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("select-start").performClick()
        onNodeWithTag("selection-delete").assertIsNotEnabled()
        onNodeWithTag("select-1").performClick()
        onNodeWithTag("select-3").performClick()

        onNodeWithTag("selection-delete").performClick()
        onNodeWithTag("selection-delete-text").assertTextContains("Apagar 2 materiais", substring = true)
        assertTrue(library.calls.none { it.startsWith("delete:") })
        onNodeWithTag("selection-delete-confirm").performClick()
        waitForIdle()

        assertEquals(listOf("delete:1", "delete:3"), library.calls.filter { it.startsWith("delete:") })
        onNodeWithTag("selection-bar").assertDoesNotExist()
        shown(2)
    }
}
