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
}
