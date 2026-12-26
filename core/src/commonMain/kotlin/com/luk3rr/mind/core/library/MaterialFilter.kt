/*
 * Filename: library/MaterialFilter.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.MaterialView

/** What narrows the materials: the tags the material must all have, without regard to case. */
data class MaterialFilter(val tags: Set<String> = emptySet()) {
    /** Whether it narrows anything at all. */
    val active: Boolean get() = tags.isNotEmpty()

    fun matches(material: MaterialView): Boolean =
        tags.all { wanted -> material.tags.any { it.equals(wanted, ignoreCase = true) } }
}

/** The materials that pass [filter], in the order they come. */
fun List<MaterialView>.filteredBy(filter: MaterialFilter): List<MaterialView> =
    if (filter.active) filter { filter.matches(it) } else this
