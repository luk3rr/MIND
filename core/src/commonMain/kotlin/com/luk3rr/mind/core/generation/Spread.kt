/*
 * Filename: generation/Spread.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import kotlin.math.floor

internal fun splitQuantity(quantity: Int, parts: Int): List<Int> =
    List(parts) { quantity / parts + if (it < quantity % parts) 1 else 0 }

private const val HALF = 0.5

/** Python's `round`: halves go to the nearest even integer. */
internal fun pyRound(value: Double): Int {
    val low = floor(value)
    val rest = value - low
    val up = rest > HALF || (rest == HALF && low.toInt() % 2 != 0)
    return low.toInt() + if (up) 1 else 0
}

/** Picks [wanted] indices evenly spread over `0 until total`. */
internal fun spreadIndices(total: Int, wanted: Int): List<Int> = when {
    wanted >= total -> List(total) { it }
    wanted == 1 -> listOf(total / 2)
    else -> List(wanted) { pyRound(it.toDouble() * (total - 1) / (wanted - 1)) }
}
