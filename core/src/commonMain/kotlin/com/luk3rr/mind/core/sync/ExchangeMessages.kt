/*
 * Filename: ExchangeMessages.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * The last change of one row, as it travels: [values] holds the whole row, with the references to other rows written
 * as their global identifiers. [stamp] and [device] say when and by whom it was written; a row that was never changed
 * since the format has them as `0` and empty.
 */
@Serializable
data class RowChange(val entity: String, val uid: String, val stamp: Long, val device: String, val values: JsonObject)

/**
 * Changes of one log, in the order they were made there. [since] is `null` for the whole content of the database;
 * [upTo] is the position of the log the batch reaches.
 */
@Serializable
data class ChangeBatch(val logId: String, val since: Long?, val upTo: Long, val changes: List<RowChange>)

/** Where the log of a database is: its identity, the writer of this copy and the last position used. */
@Serializable
data class LogHead(val logId: String, val writer: String, val lastSeq: Long, val born: LogPosition? = null)

/** A position in a log. */
@Serializable
data class LogPosition(val logId: String, val seq: Long)
