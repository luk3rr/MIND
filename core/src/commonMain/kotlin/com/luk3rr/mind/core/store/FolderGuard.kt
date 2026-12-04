/*
 * Filename: FolderGuard.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** Name of the marker file the app creates in a data folder the person chose to use as its own copy. */
const val FOLDER_MARKER_FILE: String = ".mind-kmp-data"

/** The warning the core adds to an answer while the data folder has no marker: it stays read-only. */
const val FOLDER_NOT_CLAIMED: String = "FOLDER_NOT_CLAIMED"

/** First line of the marker; anything else in the file is ignored. */
private const val MARKER_TEXT: String = "mind-kmp-data v1"

/**
 * Decides whether the app may write in a data folder. A folder is writable only when the app itself marked
 * it, so a folder that belongs to another version of the app, or any copy, is never written by accident.
 */
internal class FolderGuard(private val factory: StoreFactory, private val dataDir: String) {
    /** Whether the folder carries a valid marker. */
    suspend fun claimed(): Boolean =
        factory.folderMarkerText(dataDir)?.lineSequence()?.firstOrNull()?.trim() == MARKER_TEXT

    /** Marks the folder as the app's own copy. Call it only after the person confirmed. */
    suspend fun claim() = factory.writeFolderMarker(dataDir, "$MARKER_TEXT\n")
}
