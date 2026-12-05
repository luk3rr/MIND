/*
 * Filename: RowOrder.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.sync.RowChange
import kotlinx.serialization.json.JsonNull

private const val LIVE = 0
private const val DELETED = 1
private const val JOINED = 2

/** The topic a row says it was joined into, `null` for every other row. */
internal fun RowChange.joinedInto(): String? = values["merged_into"]?.text()

private fun EntityRules.weight(change: RowChange): Int = when {
    change.joinedInto() != null -> JOINED
    deleteWins && change.values["deleted_at"] != JsonNull -> DELETED
    else -> LIVE
}

private fun canonical(change: RowChange): String =
    change.values.entries.sortedBy { it.key }.joinToString("\u0000") { "${it.key}=${it.value}" }

/**
 * A total order of the versions of one row, the same on every device: a topic that was joined is above one that was
 * not, and between two joins the one into the smaller identifier; where deletion wins, a deleted version is above any
 * live one; then the later stamp, the device and, for two versions written at no known moment, their content. The
 * greater version of a row is the one every device ends up with, in whatever order the versions arrive.
 */
internal fun EntityRules.compare(one: RowChange, other: RowChange): Int {
    val byWeight = weight(one).compareTo(weight(other))
    val byTarget = other.joinedInto().orEmpty().compareTo(one.joinedInto().orEmpty())
    return when {
        byWeight != 0 -> byWeight
        byTarget != 0 -> byTarget
        else -> compareValuesBy(one, other, { it.stamp }, { it.device }, { canonical(it) })
    }
}
