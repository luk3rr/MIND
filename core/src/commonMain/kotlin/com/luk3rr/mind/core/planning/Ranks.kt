/*
 * Filename: planning/Ranks.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

private const val FIRST = 'a'
private const val BASE = 26

/**
 * Positions written as text that sorts in order, so that moving something changes only its own row: there is always a
 * rank between two different ones. A rank never ends in the lowest letter, which keeps room before it.
 */
object Ranks {
    /** A rank after [low] and before [high]; `null` is the start or the end of the list. [low] must sort first. */
    fun between(low: String?, high: String?): String {
        require(high == null || low.orEmpty() < high) { "no rank between $low and $high" }
        val result = StringBuilder()
        var bounded = high != null
        var index = 0
        while (true) {
            val floor = low?.getOrNull(index)?.let { it - FIRST } ?: 0
            val ceiling = if (bounded) high?.getOrNull(index)?.let { it - FIRST } ?: 0 else BASE
            if (ceiling - floor > 1) {
                result.append(FIRST + (floor + ceiling) / 2)
                return result.toString()
            }
            result.append(FIRST + floor)
            if (floor < ceiling) bounded = false
            index += 1
        }
    }

    /**
     * The new ranks that move one of [ordered] (identifier and rank) one place towards the start ([up]) or the end:
     * only its own, unless neighbours share a rank (two devices placed them there), when all are numbered again. Empty
     * when it cannot move that way.
     */
    fun moved(ordered: List<Pair<String, String>>, uid: String, up: Boolean): Map<String, String> {
        val from = ordered.indexOfFirst { it.first == uid }
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in ordered.indices) return emptyMap()
        val order = ordered.toMutableList().apply { add(to, removeAt(from)) }
        val low = order.getOrNull(to - 1)?.second
        val high = order.getOrNull(to + 1)?.second
        if (high == null || low.orEmpty() < high) return mapOf(uid to between(low, high))
        var rank: String? = null
        return order.associate { item -> item.first to between(rank, null).also { rank = it } }
    }
}
