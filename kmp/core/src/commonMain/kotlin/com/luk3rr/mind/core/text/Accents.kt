/*
 * Filename: Accents.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.text

private const val ACCENTED = "àáâãäåçèéêëìíîïñòóôõöùúûüýÿÀÁÂÃÄÅÇÈÉÊËÌÍÎÏÑÒÓÔÕÖÙÚÛÜÝ"
private const val PLAIN = "aaaaaaceeeeiiiinooooouuuuyyAAAAAACEEEEIIIINOOOOOUUUUY"

/** The text without the accents of the Latin letters, as NFD followed by the removal of the marks would leave it. */
internal fun withoutMarks(text: String) = text.map { char ->
    val at = ACCENTED.indexOf(char)
    if (at >= 0) PLAIN[at] else char
}.joinToString("")
