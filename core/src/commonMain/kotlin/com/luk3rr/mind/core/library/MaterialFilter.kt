/*
 * Filename: library/MaterialFilter.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.MaterialView

/**
 * What narrows the materials: the tags the material must all have, without regard to case, and whether it was read.
 * Only a PDF is read or not, so both choices of [read] leave the other materials out.
 */
data class MaterialFilter(val tags: Set<String> = emptySet(), val read: ReadFilter = ReadFilter.ALL) {
    /** Whether it narrows anything at all. */
    val active: Boolean get() = tags.isNotEmpty() || read != ReadFilter.ALL

    fun matches(material: MaterialView): Boolean =
        read.accepts(material) && tags.all { wanted -> material.tags.any { it.equals(wanted, ignoreCase = true) } }
}

private fun ReadFilter.accepts(material: MaterialView): Boolean =
    this == ReadFilter.ALL || (material.kind == "pdf" && material.read == (this == ReadFilter.READ))

/** The materials that pass [filter], in the order they come. */
fun List<MaterialView>.filteredBy(filter: MaterialFilter): List<MaterialView> =
    if (filter.active) filter { filter.matches(it) } else this
