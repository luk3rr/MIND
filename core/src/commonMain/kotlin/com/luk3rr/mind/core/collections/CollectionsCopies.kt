/*
 * Filename: collections/CollectionsCopies.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

/** The files of the backups of the collections of a data folder; the platform modules implement it. */
interface CollectionsCopies {
    /**
     * Writes the zip of a backup as `collections-backups/<name>.zip` of the data folder, with the manifest and a
     * consistent copy of `collections.db`, and answers where it is. The file gets its name only once it is whole; when
     * it cannot be made this throws.
     */
    suspend fun keep(name: String, manifestJson: String): String
}
