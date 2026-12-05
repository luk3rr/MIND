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

private fun EntityRules.weight(change: RowChange): Int =
    if (deleteWins && change.values["deleted_at"] != JsonNull) DELETED else LIVE

private fun canonical(change: RowChange): String =
    change.values.entries.sortedBy { it.key }.joinToString("\u0000") { "${it.key}=${it.value}" }

/**
 * A total order of the versions of one row, the same on every device: where deletion wins, a deleted version is above
 * any live one; then the later stamp, the device and, for two versions written at no known moment, their content.
 * The greater version of a row is the one every device ends up with, in whatever order the versions arrive.
 */
internal fun EntityRules.compare(one: RowChange, other: RowChange): Int = compareValuesBy(
    one,
    other,
    { weight(it) },
    { it.stamp },
    { it.device },
    { canonical(it) },
)
