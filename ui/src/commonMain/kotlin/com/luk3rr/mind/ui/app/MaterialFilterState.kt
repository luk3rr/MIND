/*
 * Filename: MaterialFilterState.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.library.MaterialFilter
import com.luk3rr.mind.core.library.ReadFilter
import com.luk3rr.mind.core.library.filteredBy
import com.luk3rr.mind.core.listing.NaturalOrder

/** The tags in use in a workspace and the ones the person chose to see; shared by the screens that list materials. */
class MaterialFilterState {
    /** The tags that some material has, in the spelling in use. */
    var tags: List<String> by mutableStateOf(emptyList())
        private set
    var filter by mutableStateOf(MaterialFilter())
        private set

    /** How many materials there are in all. */
    var total by mutableStateOf(0)
        private set

    /** Takes what the library answered, dropping the parts of the filter that no longer exist. */
    fun update(list: MaterialList) {
        tags = list.tags
        total = list.materials.size
        filter = filter.copy(tags = filter.tags.filter { wanted -> tags.any { it.equals(wanted, true) } }.toSet())
    }

    /** Adds the tag to the filter, or takes it out if it is there. */
    fun toggleTag(tag: String) {
        val has = filter.tags.any { it.equals(tag, true) }
        val next = if (has) filter.tags.filterNot { it.equals(tag, true) }.toSet() else filter.tags + tag
        filter = filter.copy(tags = next)
    }

    fun showRead(read: ReadFilter) {
        filter = filter.copy(read = read)
    }

    fun clear() {
        filter = MaterialFilter()
    }

    fun apply(materials: List<MaterialView>): List<MaterialView> = materials.filteredBy(filter)

    /** "tags #prova #lista · lidos", what narrows the list; empty when nothing does. */
    fun description(): String {
        val tagged = filter.tags.sortedWith(NaturalOrder).takeIf { it.isNotEmpty() }
            ?.joinToString(" ") { "#$it" }?.let { (if (filter.tags.size == 1) "tag " else "tags ") + it }
        val read = filter.read.takeIf { it != ReadFilter.ALL }?.label?.lowercase()
        return listOfNotNull(tagged, read).joinToString(" · ")
    }

    /** "2 de 9 materiais" while the list is narrowed; `null` when it is not. */
    fun summary(shown: Int): String? =
        if (filter.active) "${description().replaceFirstChar { it.uppercase() }} · $shown de $total materiais" else null
}

/** "1 material", "4 materiais". */
internal fun materialsText(count: Int) = if (count == 1) "1 material" else "$count materiais"
