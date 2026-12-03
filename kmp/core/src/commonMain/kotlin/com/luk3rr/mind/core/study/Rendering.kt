/*
 * Filename: Rendering.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.contract.Piece

private const val GAP = "[…]"
private val CLOZE = Regex("""\{\{c\d+::([\s\S]+?)\}\}""")

/** A card text with its cloze gaps readable in one line: `{{c1::term}}` becomes `[term]`. */
fun clozePlain(text: String): String = CLOZE.replace(text) { "[${it.groupValues[1]}]" }

/** The front and back of a card as pieces; `hit` marks a cloze gap (`cardSides` of the TypeScript core). */
internal fun cardSides(subtype: String, front: String, back: String): Pair<List<Piece>, List<Piece>> {
    if (subtype != "cloze") return listOf(Piece(front, false)) to listOf(Piece(back, false))
    val extra = if (back.isBlank()) emptyList() else listOf(Piece("\n\n" + back.trim(), false))
    return clozePieces(front, false) to clozePieces(front, true) + extra
}

private fun clozePieces(text: String, reveal: Boolean): List<Piece> {
    val pieces = mutableListOf<Piece>()
    var position = 0
    for (match in CLOZE.findAll(text)) {
        val start = match.range.first
        if (start > position) pieces += Piece(text.substring(position, start), false)
        pieces += Piece(if (reveal) match.groupValues[1] else GAP, true)
        position = match.range.last + 1
    }
    if (position < text.length) pieces += Piece(text.substring(position), false)
    return pieces
}
