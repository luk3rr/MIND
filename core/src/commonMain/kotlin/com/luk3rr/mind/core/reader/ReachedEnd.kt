/*
 * Filename: reader/ReachedEnd.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

/**
 * Whether going from the page [before] (`null` when never read) to [page] is reaching the end of a PDF of [pages].
 * Staying on the last page is not, so a PDF the person unmarked there stays unmarked until they come to its end again.
 */
fun reachedEnd(before: Int?, page: Int, pages: Int?): Boolean =
    pages != null && pages > 0 && page >= pages && (before == null || before < pages)
