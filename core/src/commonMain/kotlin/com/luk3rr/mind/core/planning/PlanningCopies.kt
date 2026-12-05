/*
 * Filename: planning/PlanningCopies.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.backup.ByteSink

/** The files of the backups of the planning of a data folder; the platform modules implement it. */
interface PlanningCopies {
    /** Writes the zip of a backup to [sink]: the manifest and a consistent copy of `planning.db`. */
    suspend fun write(manifestJson: String, sink: ByteSink)

    /**
     * Writes the same zip as `planning-backups/<name>.zip` of the data folder and answers where it is. The file gets
     * its name only once it is whole; when it cannot be made this throws.
     */
    suspend fun keep(name: String, manifestJson: String): String
}
