/*
 * Filename: store/ImportReads.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** The reads of the import; the defaults are for stores that hold no items. */
interface ImportReads {
    /** The `payload_json` of every item of [kind] ("card" or "question") that was not discarded. */
    suspend fun payloadsOfKind(kind: String): List<String> = emptyList()
}
