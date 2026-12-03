/*
 * Filename: FilterStore.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyFilter
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

private const val TOPIC = "topic"
private const val MATERIAL = "material"
private const val SUBTYPE = "subtype"

/** The filter of one study queue, remembered between runs; without a memory it only lasts while the app runs. */
class FilterStore(private val memory: SessionMemory? = null, private val key: String = "") {
    fun load(): StudyFilter {
        val parts = memory?.preference("filter.$key").orEmpty().split('|').mapNotNull { part ->
            val (name, value) = part.split(':', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            name to value
        }.toMap()
        return StudyFilter(
            topicId = parts[TOPIC]?.toIntOrNull()?.takeIf { it >= 1 },
            materialId = parts[MATERIAL]?.toIntOrNull()?.takeIf { it >= 1 },
            subtype = parts[SUBTYPE]?.takeIf { it.isNotEmpty() },
        )
    }

    fun save(filter: StudyFilter) {
        val parts = listOfNotNull(
            filter.topicId?.let { "$TOPIC:$it" },
            filter.materialId?.let { "$MATERIAL:$it" },
            filter.subtype?.let { "$SUBTYPE:$it" },
        )
        memory?.savePreference("filter.$key", parts.joinToString("|").takeIf { it.isNotEmpty() })
    }
}

internal fun Facet.number(): Int? = (key as? JsonPrimitive)?.intOrNull

internal fun Facet.text(): String? = (key as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

/** The filter without the parts that point at something that no longer has items. */
internal fun StudyFilter.within(facets: StudyFacets): StudyFilter = StudyFilter(
    topicId = topicId?.takeIf { id -> facets.topics.any { it.number() == id } },
    materialId = materialId?.takeIf { id -> facets.materials.any { it.number() == id } },
    subtype = subtype?.takeIf { name -> facets.subtypes.any { it.text() == name } },
)
