/*
 * Filename: WriteSignal.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** Something this device wrote and committed in a database that is exchanged; it carries no data. */
sealed interface WriteSignal {
    /** The workspace in [folder] of the data folder. */
    data class Workspace(val folder: String) : WriteSignal

    /** The study planning. */
    data object Planning : WriteSignal

    /** The collections of workspaces. */
    data object Collections : WriteSignal

    /** The catalog of books. */
    data object Acervo : WriteSignal
}
