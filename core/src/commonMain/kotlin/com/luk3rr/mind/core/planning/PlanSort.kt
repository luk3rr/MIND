/*
 * Filename: planning/PlanSort.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.listing.NaturalKey

/** The order the cards are shown in. [MANUAL] is the one chosen by hand, the only one that is written. */
enum class PlanSort { MANUAL, DUE_SOONEST, DUE_LATEST, NEWEST, OLDEST, NAME, NAME_REVERSED }

/**
 * These, which come in the manual order, in the order of [sort]; the ones that tie keep the manual order, and the ones
 * without a due date go last whichever way the due dates run. Names go in the order of [NaturalKey].
 */
fun <T> List<T>.inOrderOf(sort: PlanSort, task: (T) -> TaskView): List<T> {
    fun due(item: T) = task(item).due?.date
    fun created(item: T) = task(item).createdAt
    fun name(item: T) = NaturalKey(task(item).title)
    val order: Comparator<T> = when (sort) {
        PlanSort.MANUAL -> return this
        PlanSort.DUE_SOONEST -> compareBy<T> { due(it) == null }.thenBy { due(it) }
        PlanSort.DUE_LATEST -> compareBy<T> { due(it) == null }.thenByDescending { due(it) }
        PlanSort.NEWEST -> compareByDescending { created(it) }
        PlanSort.OLDEST -> compareBy { created(it) }
        PlanSort.NAME -> compareBy { name(it) }
        PlanSort.NAME_REVERSED -> compareByDescending { name(it) }
    }
    return sortedWith(order)
}
