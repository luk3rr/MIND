/*
 * Filename: planning/CardIds.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.store.PlanningWriter

private val PREFIX = Regex("[A-Z][A-Z0-9]{1,9}")

/** A place a task had on the board of a subject. */
data class CardPlace(val subjectUid: String, val number: Int)

/** What has to be written so that the identifiers hold: nothing, most of the time. */
internal data class Numbering(val clearedPrefixes: List<String>, val numbers: Map<String, Int>) {
    val isEmpty: Boolean get() = clearedPrefixes.isEmpty() && numbers.isEmpty()
}

/**
 * The identifiers of the cards. The answer depends only on the rows, so two devices with the same rows write the same
 * values, whatever order the changes reached them in.
 */
internal object CardIds {
    private val SUBJECT_ORDER = compareBy<SubjectRow>({ it.createdAt }, { it.uid })
    private val TASK_ORDER = compareBy<TaskRow>({ it.createdAt }, { it.rank }, { it.uid })

    /** The prefix as it is stored, or `null` when what was typed cannot be one. */
    fun prefix(raw: String): String? = raw.trim().uppercase().takeIf { PREFIX.matches(it) }

    fun format(prefix: String?, number: Int?): String? = number?.let { n -> prefix?.let { "$it-$n" } }

    fun settle(rows: PlanRows): Numbering {
        val there = rows.subjects.filter { !it.deleted }
        // Two devices may have given the same prefix to two subjects: the older one keeps it.
        val prefixed = there.filter { it.prefix != null }.sortedWith(SUBJECT_ORDER).groupBy { it.prefix }.values
        val cleared = prefixed.flatMap { it.drop(1) }.map { it.uid }
        val numbers = mutableMapOf<String, Int>()
        prefixed.map { it.first().uid }.forEach { numbers += numbered(rows, it) }
        return Numbering(cleared, numbers)
    }

    /**
     * The numbers to give on the board of a subject: to the live tasks without one and to those that share it with an
     * older one. A number once used there is never given again.
     */
    private fun numbered(rows: PlanRows, subjectUid: String): Map<String, Int> {
        val own = rows.tasks.filter { it.subjectUid == subjectUid }
        val former = rows.tasks.flatMap { it.former }.filter { it.subjectUid == subjectUid }.map { it.number }
        var last = (own.mapNotNull { it.number } + former).maxOrNull() ?: 0
        val live = own.filter { !it.deleted }.sortedWith(TASK_ORDER)
        val kept = live.filter { it.number != null }.distinctBy { it.number }.map { it.uid }.toSet()
        return live.filter { it.uid !in kept }.associate { it.uid to ++last }
    }
}

/** Gives the cards the identifiers they lack, inside the transaction that is open. */
internal fun PlanningWriter.settleCardIds() {
    val numbering = CardIds.settle(rows())
    if (numbering.isEmpty) return
    numbering.clearedPrefixes.forEach { savePrefix(it, null) }
    val byUid = rows().tasks.associateBy { it.uid }
    numbering.numbers.forEach { (uid, number) -> saveNumber(uid, number, byUid.getValue(uid).former) }
}
