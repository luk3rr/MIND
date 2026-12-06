/*
 * Filename: library/MaterialFilter.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.FolderChoice
import com.luk3rr.mind.core.contract.MaterialView

/**
 * What narrows the materials: the folder (`null` is every folder, [FolderChoice.none] is "Sem pasta") and the tags the
 * material must all have, without regard to case. The folder and the tags combine with "and".
 */
data class MaterialFilter(val folder: FolderChoice? = null, val tags: Set<String> = emptySet()) {
    /** Whether it narrows anything at all. */
    val active: Boolean get() = folder != null || tags.isNotEmpty()

    fun matches(material: MaterialView): Boolean = inFolder(material) && hasTags(material)

    private fun inFolder(material: MaterialView) = when {
        folder == null -> true
        folder.none -> material.folderId == null
        else -> material.folderId == folder.folderId
    }

    private fun hasTags(material: MaterialView) =
        tags.all { wanted -> material.tags.any { it.equals(wanted, ignoreCase = true) } }
}

/** The materials that pass [filter], in the order they come. */
fun List<MaterialView>.filteredBy(filter: MaterialFilter): List<MaterialView> =
    if (filter.active) filter { filter.matches(it) } else this
