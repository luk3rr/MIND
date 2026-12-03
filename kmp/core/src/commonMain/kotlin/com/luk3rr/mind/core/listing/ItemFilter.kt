/*
 * Filename: ItemFilter.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.listing

import com.luk3rr.mind.core.contract.ItemInfo

/** The value of [ItemFilter.topicId] that asks for the items without a topic; topic ids start at 1. */
const val WITHOUT_TOPIC = 0

private const val DISCARDED_STATUS = "discarded"

/** Which items of the catalog are shown by their status; [IN_USE] is everything that was not discarded. */
enum class StatusChoice(private val accepted: (String) -> Boolean) {
    IN_USE({ it != DISCARDED_STATUS }),
    DRAFT({ it == "draft" }),
    APPROVED({ it == "approved" }),
    DISCARDED({ it == DISCARDED_STATUS }),
    ALL({ true }),
    ;

    fun accepts(status: String): Boolean = accepted(status)
}

/** What the list of all items is restricted to; `null` in a field means any. */
data class ItemFilter(
    val status: StatusChoice = StatusChoice.IN_USE,
    val kind: String? = null,
    val origin: String? = null,
    val materialId: Int? = null,
    /** A topic, or [WITHOUT_TOPIC]. */
    val topicId: Int? = null,
) {
    fun accepts(item: ItemInfo): Boolean = status.accepts(item.status) &&
        (kind == null || item.kind == kind) &&
        (origin == null || item.origin == origin) &&
        (materialId == null || item.materialId == materialId) &&
        (topicId == null || (item.topicId ?: WITHOUT_TOPIC) == topicId)
}
