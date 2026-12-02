/*
 * Filename: generation/Planning.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.store.SourceChunkRow

private const val BATCH_CHARS = 6000

/** How much a batch of whole units may hold: more than a batch by size, so a unit is never cut. */
private const val UNIT_BATCH_MAX_CHARS = 9000
internal const val CARDS_PER_BATCH = 5
internal const val QUESTIONS_PER_BATCH = 3

/** The roles an item may be made from, by kind. A question may be inspired by an exam question, a card may not. */
private val CARD_SOURCES = setOf("concept", "example", "commentary")
private val QUESTION_SOURCES = CARD_SOURCES + "exam_question"

/** A chunk as a batch carries it; with [context] it is only there to be understood and is never a source. */
internal data class SourceChunk(val row: SourceChunkRow, val context: Boolean = false) {
    val id get() = row.id
    val text get() = row.text

    val label: String
        get() = listOfNotNull(row.materialTitle, row.page?.let { "p.$it" }, row.section?.ifEmpty { null })
            .joinToString(" ")
}

internal class PlannedBatch(val chunks: List<SourceChunk>, val count: Int)

private fun charsOf(chunks: List<SourceChunk>) = chunks.sumOf { it.text.length }

/** The first chunk of a batch that can be a source: what tells one batch from another. */
private fun keyOf(batch: List<SourceChunk>): Int? = (batch.firstOrNull { !it.context } ?: batch.firstOrNull())?.id

/** Puts pieces together, in order, while they fit in [maxChars]; a piece is never cut. */
private fun pack(pieces: List<List<SourceChunk>>, maxChars: Int = BATCH_CHARS): List<List<SourceChunk>> {
    val batches = mutableListOf<List<SourceChunk>>()
    var current = mutableListOf<SourceChunk>()
    for (piece in pieces) {
        if (current.isNotEmpty() && charsOf(current) + charsOf(piece) > maxChars) {
            batches += current
            current = mutableListOf()
        }
        current += piece
    }
    if (current.isNotEmpty()) batches += current
    return batches
}

/** Batches by size, for a material that was not analyzed and for training by topic. */
internal fun makeBatches(chunks: List<SourceChunk>): List<List<SourceChunk>> = pack(chunks.map { listOf(it) })

private fun unitsOf(chunks: List<SourceChunk>): List<List<SourceChunk>> {
    val units = mutableListOf<MutableList<SourceChunk>>()
    for (chunk in chunks) {
        val last = units.lastOrNull()
        if (last != null && chunk.row.unit != null && last.first().row.unit == chunk.row.unit) {
            last += chunk
        } else {
            units += mutableListOf(chunk)
        }
    }
    return units
}

/** One unit as pieces of a batch: its sources with the context of the unit, split only when it is too big. */
private fun piecesOf(unit: List<SourceChunk>, allowed: Set<String>): List<List<SourceChunk>> {
    val (sources, others) = unit.partition { it.row.role == null || it.row.role in allowed }
    val context = others.filter { it.row.role != "other" }.map { it.copy(context = true) }
    return when {
        sources.isEmpty() -> emptyList()
        charsOf(sources) + charsOf(context) <= UNIT_BATCH_MAX_CHARS -> listOf((sources + context).sortedBy { it.id })
        else -> pack(sources.map { listOf(it) }, UNIT_BATCH_MAX_CHARS).map { part -> part.sortedBy { it.id } }
    }
}

/**
 * Batches made of whole units of an analyzed material, for one kind of item. A chunk whose role may not be a source is
 * left out, except as context for the others of its unit; the pages that are not content are never sent. A chunk
 * without a role is taken as content.
 */
internal fun unitBatches(chunks: List<SourceChunk>, kind: String): List<List<SourceChunk>> {
    val allowed = if (kind == "card") CARD_SOURCES else QUESTION_SOURCES
    return pack(unitsOf(chunks).flatMap { piecesOf(it, allowed) })
}

/** Picks batches among [batches] and splits the quantity among them: spread over them, or the first ones. */
internal fun planFrom(
    batches: List<List<SourceChunk>>,
    quantity: Int,
    perBatch: Int,
    spread: Boolean,
): List<PlannedBatch> {
    if (batches.isEmpty() || quantity < 1) return emptyList()
    val wanted = minOf((quantity + perBatch - 1) / perBatch, batches.size)
    val indices = if (spread) spreadIndices(batches.size, wanted) else List(wanted) { it }
    val counts = splitQuantity(quantity, wanted)
    return indices.mapIndexed { position, index -> PlannedBatch(batches[index], counts[position]) }
}

/** The batches of a second round: the content the first one did not use, with the missing quantity split among them. */
internal fun planMore(
    batches: List<List<SourceChunk>>,
    planned: List<PlannedBatch>,
    missing: Int,
    perBatch: Int,
    spread: Boolean,
): List<PlannedBatch> {
    val used = planned.map { keyOf(it.chunks) }.toSet()
    return planFrom(batches.filter { keyOf(it) !in used }, missing, perBatch, spread)
}
