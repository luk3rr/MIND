/*
 * Filename: Interleave.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.contract.MixBy
import kotlin.math.sign

/** The key of the group an item belongs to when it has none. */
internal const val NO_KEY = "none"

private const val KEY_PREFIX = 2

/** The group key of an item: `t:<topic id>`, `m:<material id>` or `none`. */
internal fun mixKeyOf(by: MixBy, topicId: Int?, materialId: Int?): String {
    val id = if (by == MixBy.TOPIC) topicId else materialId
    return when {
        id == null -> NO_KEY
        by == MixBy.TOPIC -> "t:$id"
        else -> "m:$id"
    }
}

/** What `Number(key.slice(2))` gives in JavaScript: an empty text is 0 and a text that is no number is NaN. */
private fun idOf(key: String): Double =
    key.drop(KEY_PREFIX).trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() ?: Double.NaN }

/**
 * Group order: by identifier, ascending, with the group that has no key last. The result is NaN when a key that came
 * from outside (`afterKey`) is not well formed; the TypeScript core treats that as "not after", and so does this.
 */
private fun compareKeys(a: String, b: String): Double = when {
    a == b -> 0.0
    a == NO_KEY -> 1.0
    b == NO_KEY -> -1.0
    else -> idOf(a) - idOf(b)
}

/**
 * The next item of a rotation over [items] (already in priority order): the first item of the first group whose key
 * follows [afterKey], going back to the first group after the last one. The same input always gives the same item.
 */
internal fun <T> pick(items: List<T>, keyOf: (T) -> String, afterKey: String?): T? {
    val firstOf = LinkedHashMap<String, T>()
    for (item in items) firstOf.getOrPut(keyOf(item)) { item }
    if (firstOf.isEmpty()) return null
    val keys = firstOf.keys.sortedWith { a, b -> compareKeys(a, b).let { if (it.isNaN()) 0 else it.sign.toInt() } }
    val chosen = afterKey?.let { after -> keys.firstOrNull { compareKeys(it, after) > 0 } } ?: keys.first()
    return firstOf.getValue(chosen)
}
