/*
 * Filename: OpeningNotes.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File
import java.security.MessageDigest

/**
 * A fault of the native engine ends the app and cannot be caught. A book is noted before it is opened and the note is
 * removed after: a note that stayed means the book brought the app down, and it is not tried again while the file is
 * the same.
 */
internal class OpeningNotes(private val folder: File) {
    private fun noteOf(file: File): File {
        val key = "${file.path}\n${file.length()}\n${file.lastModified()}"
        val hash = MessageDigest.getInstance("SHA-256").digest(key.encodeToByteArray())
        return File(folder, hash.joinToString("") { "%02x".format(it) })
    }

    fun <T> noting(file: File, open: () -> T): T {
        val note = noteOf(file)
        if (note.exists()) throw bookRefused()
        folder.mkdirs()
        note.createNewFile()
        try {
            return open()
        } finally {
            note.delete()
        }
    }
}
