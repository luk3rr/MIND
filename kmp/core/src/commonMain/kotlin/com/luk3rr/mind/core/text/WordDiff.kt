/*
 * Filename: WordDiff.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.text

/** What happens to a piece of a text between its two versions. */
enum class DiffKind { SAME, REMOVED, ADDED }

data class DiffSegment(val text: String, val kind: DiffKind)

/** The words and the runs of spaces of a text, in order. */
private fun tokens(text: String): List<String> {
    val out = mutableListOf<String>()
    var start = 0
    for (index in 1..text.length) {
        if (index == text.length || isJsSpace(text[index]) != isJsSpace(text[start])) {
            out += text.substring(start, index)
            start = index
        }
    }
    return out
}

/** `table[i][j]` is the size of the longest common subsequence of `a` from `i` and `b` from `j`. */
private fun commonSizes(a: List<String>, b: List<String>): Array<IntArray> {
    val table = Array(a.size + 1) { IntArray(b.size + 1) }
    for (i in a.indices.reversed()) {
        for (j in b.indices.reversed()) {
            table[i][j] = if (a[i] == b[j]) table[i + 1][j + 1] + 1 else maxOf(table[i + 1][j], table[i][j + 1])
        }
    }
    return table
}

/**
 * The words that stay, go and come between two texts (longest common subsequence of words, with the spaces kept so
 * both texts can be put back together), as `wordDiff` of the TypeScript app does.
 */
fun wordDiff(before: String, after: String): List<DiffSegment> {
    val a = tokens(before)
    val b = tokens(after)
    val common = commonSizes(a, b)
    val out = mutableListOf<DiffSegment>()
    fun push(kind: DiffKind, text: String) {
        val last = out.lastOrNull()
        if (last?.kind ==
            kind
        ) {
            out[out.lastIndex] = DiffSegment(last.text + text, kind)
        } else {
            out += DiffSegment(text, kind)
        }
    }
    var i = 0
    var j = 0
    while (i < a.size && j < b.size) {
        when {
            a[i] == b[j] -> {
                push(DiffKind.SAME, a[i++])
                j++
            }

            common[i + 1][j] >= common[i][j + 1] -> push(DiffKind.REMOVED, a[i++])

            else -> push(DiffKind.ADDED, b[j++])
        }
    }
    while (i < a.size) push(DiffKind.REMOVED, a[i++])
    while (j < b.size) push(DiffKind.ADDED, b[j++])
    return out
}
