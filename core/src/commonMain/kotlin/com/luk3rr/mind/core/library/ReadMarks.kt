/*
 * Filename: library/ReadMarks.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

/** The `meta` key that says whether a material was read, by the identifier it has on every device. */
internal fun readKey(materialUid: String) = "reader.read.$materialUid"

/** The value under [readKey]: an unmark is kept too, so that it travels to the other devices. */
internal fun readValue(read: Boolean) = if (read) "1" else "0"

/** Which PDFs a list shows, by whether they were read. */
enum class ReadFilter(val key: String) {
    ALL("all"),
    READ("read"),
    UNREAD("unread"),
    ;

    companion object {
        fun of(key: String?): ReadFilter = entries.firstOrNull { it.key == key } ?: ALL
    }
}
