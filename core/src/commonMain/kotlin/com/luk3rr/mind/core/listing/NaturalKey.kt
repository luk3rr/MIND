/*
 * Filename: NaturalKey.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.listing

/**
 * A name as lists put it in order: runs of digits count by their value, however long, so "2." comes before "10.";
 * case and accents are ignored, as in [plain]; and numbers come before letters, as file managers do.
 *
 * The order is total: names that only differ in leading zeros go the shorter run first ("1", then "01"), and names
 * that only differ in case or accents go by their original text.
 */
class NaturalKey(private val text: String) : Comparable<NaturalKey> {
    private val folded = plain(text)

    override fun compareTo(other: NaturalKey): Int {
        val byName = compareNatural(folded, other.folded)
        return if (byName != 0) byName else text.compareTo(other.text)
    }

    override fun equals(other: Any?) = other is NaturalKey && other.text == text

    override fun hashCode() = text.hashCode()
}

/** The order of names, see [NaturalKey]. */
val NaturalOrder: Comparator<String> = Comparator { a, b -> NaturalKey(a).compareTo(NaturalKey(b)) }

/** The items in the order of the names [name] gives them, folding each name only once. */
fun <T> Iterable<T>.sortedByName(name: (T) -> String): List<T> =
    map { NaturalKey(name(it)) to it }.sortedBy { it.first }.map { it.second }

private fun compareNatural(a: String, b: String): Int {
    var i = 0
    var j = 0
    var difference = 0
    // Decides only between names that are otherwise the same: the first run written with fewer zeros goes first.
    var zeros = 0
    while (difference == 0 && i < a.length && j < b.length) {
        if (isDigit(a[i]) && isDigit(b[j])) {
            val endA = digitsEnd(a, i)
            val endB = digitsEnd(b, j)
            difference = compareValues(a.substring(i, endA), b.substring(j, endB))
            if (zeros == 0) zeros = (endA - i).compareTo(endB - j)
            i = endA
            j = endB
        } else {
            difference = a[i++].compareTo(b[j++])
        }
    }
    if (difference == 0) difference = (a.length - i).compareTo(b.length - j)
    return if (difference != 0) difference else zeros
}

private fun isDigit(char: Char) = char in '0'..'9'

private fun digitsEnd(text: String, start: Int): Int {
    var end = start
    while (end < text.length && isDigit(text[end])) end++
    return end
}

/** Two runs of digits by their value, without turning them into numbers that could overflow. */
private fun compareValues(a: String, b: String): Int {
    val left = a.trimStart('0')
    val right = b.trimStart('0')
    return if (left.length != right.length) left.length.compareTo(right.length) else left.compareTo(right)
}
