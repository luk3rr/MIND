/*
 * Filename: NameOrderTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.ui.app.BookOrder
import com.luk3rr.mind.ui.app.ItemsModel
import com.luk3rr.mind.ui.app.MaterialFilterState
import com.luk3rr.mind.ui.app.MaterialOrder
import com.luk3rr.mind.ui.app.PdfChoice
import com.luk3rr.mind.ui.app.PdfKey
import com.luk3rr.mind.ui.app.pdfGroups
import com.luk3rr.mind.ui.app.suggestions
import com.luk3rr.mind.ui.app.visibleBooks
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private val NAMES = listOf("10. Dez", "1. Um", "Álgebra", "2. Dois", "Zoologia")
private val IN_ORDER = listOf("1. Um", "2. Dois", "10. Dez", "Álgebra", "Zoologia")

/** Every list the screens order by name puts "10." after "2.". */
class NameOrderTest {
    @Test
    fun theMaterialsByName() {
        val materials = NAMES.mapIndexed { index, title -> material(index + 1, title) }
        assertEquals(IN_ORDER, MaterialOrder.NAME.sort(materials).map { it.title })
        assertEquals(IN_ORDER.reversed(), MaterialOrder.NAME_REVERSED.sort(materials).map { it.title })
    }

    @Test
    fun theBooksOfTheAcervo() {
        val books = NAMES.mapIndexed { index, title -> book("b$index", title) }
        assertEquals(IN_ORDER, visibleBooks(books, "", BookOrder.NAME).map { it.title })
        assertEquals(IN_ORDER.reversed(), visibleBooks(books, "", BookOrder.NAME_REVERSED).map { it.title })
        // Books never opened are told apart by name.
        assertEquals(IN_ORDER, visibleBooks(books, "", BookOrder.OPENED).map { it.title })
    }

    @Test
    fun thePickerOfPdfs() {
        val choices = NAMES.mapIndexed { index, title -> PdfChoice(PdfKey.Book("b$index"), title, "") }
        val groups = pdfGroups(emptyList(), choices, emptyList(), emptySet(), "", null)
        assertEquals(IN_ORDER, groups.single().choices.map { it.title })
    }

    @Test
    fun theTopicsSuggestedWithAsManyItems() {
        val topics = NAMES.mapIndexed { index, name -> TopicInfo(index + 1, name, 1, 0) }
        assertEquals(IN_ORDER, suggestions(topics, "", all = true).map { it.name })
    }

    @Test
    fun theTagsThatNarrowTheMaterials() {
        val state = MaterialFilterState()
        state.update(MaterialList(emptyList(), NAMES))
        listOf("10. Dez", "2. Dois").forEach(state::toggleTag)
        assertEquals("tags #2. Dois #10. Dez", state.description())
    }

    @Test
    fun theMaterialsThatFilterTheItems() = runTest {
        val core = ScriptedCore(ScriptedStudy(cards(1)))
        core.catalog = NAMES.mapIndexed { index, title ->
            ItemInfo(
                index + 1, "card", "qa", "frente", "verso", "approved", null, null, index + 1, title, false,
                "2026-03-10T15:00:00.000Z", "manual", title, 1, false,
            )
        }
        val model = ItemsModel(core, 1)
        model.load()
        assertEquals(IN_ORDER, model.materials.map { it.second })
    }
}
