/*
 * Filename: MaterialFilterState.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.contract.FolderChoice
import com.luk3rr.mind.core.contract.FolderView
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.library.MaterialFilter
import com.luk3rr.mind.core.library.filteredBy

/**
 * The folders and tags in use in a workspace and what the person chose to see of them; shared by the screens that
 * list materials.
 */
class MaterialFilterState {
    var folders: List<FolderView> by mutableStateOf(emptyList())
        private set

    /** The tags that some material has, in the spelling in use. */
    var tags: List<String> by mutableStateOf(emptyList())
        private set
    var filter by mutableStateOf(MaterialFilter())
        private set

    /** How many materials have no folder, among those of the last list. */
    var withoutFolder by mutableStateOf(0)
        private set

    /** How many materials there are in all. */
    var total by mutableStateOf(0)
        private set

    /** Takes what the library answered, dropping the parts of the filter that no longer exist. */
    fun update(list: MaterialList) {
        folders = list.folders
        tags = list.tags
        total = list.materials.size
        withoutFolder = list.materials.count { it.folderId == null }
        val folder = filter.folder?.takeIf { it.none || folders.any { known -> known.id == it.folderId } }
        filter = MaterialFilter(folder, filter.tags.filter { wanted -> tags.any { it.equals(wanted, true) } }.toSet())
    }

    fun chooseFolder(choice: FolderChoice?) {
        filter = filter.copy(folder = choice)
    }

    /** Adds the tag to the filter, or takes it out if it is there. */
    fun toggleTag(tag: String) {
        val has = filter.tags.any { it.equals(tag, true) }
        filter =
            filter.copy(tags = if (has) filter.tags.filterNot { it.equals(tag, true) }.toSet() else filter.tags + tag)
    }

    fun clear() {
        filter = MaterialFilter()
    }

    fun apply(materials: List<MaterialView>): List<MaterialView> = materials.filteredBy(filter)

    /** The name of the folder that is chosen, as the person reads it. */
    val folderName: String?
        get() = filter.folder?.let { choice ->
            if (choice.none) NO_FOLDER else folders.firstOrNull { it.id == choice.folderId }?.name
        }

    /** "Pasta “Cálculo I” · tag #prova", what narrows the list; empty when nothing does. */
    fun description(): String = listOfNotNull(
        folderName?.let { if (filter.folder?.none == true) it else "pasta “$it”" },
        filter.tags.sortedBy { it.lowercase() }.takeIf { it.isNotEmpty() }
            ?.joinToString(" ") { "#$it" }?.let { (if (filter.tags.size == 1) "tag " else "tags ") + it },
    ).joinToString(" · ")

    /** "2 de 9 materiais" while the list is narrowed; `null` when it is not. */
    fun summary(shown: Int): String? =
        if (filter.active) "${description().replaceFirstChar { it.uppercase() }} · $shown de $total materiais" else null

    companion object {
        const val NO_FOLDER = "Sem pasta"
    }
}
