/*
 * Filename: WriterLock.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Name of the lock file in the data folder. The app that writes the data creates it. */
const val WRITER_LOCK_FILE: String = ".mind-writer.lock"

/** The warning the core adds to an answer when another app may be writing the same data. */
const val WRITER_ACTIVE: String = "WRITER_ACTIVE"

/** What the lock file says: which app, which process, since when and which version. */
@Serializable
data class WriterLock(val app: String, val pid: Int, val startedAt: String, val version: String = "") {
    companion object {
        private val lenient = Json { ignoreUnknownKeys = true }

        /** Reads the lock file text; anything that is not a valid lock is `null`, never an error. */
        fun parse(text: String): WriterLock? = try {
            lenient.decodeFromString(serializer(), text)
        } catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
            null
        }
    }
}
