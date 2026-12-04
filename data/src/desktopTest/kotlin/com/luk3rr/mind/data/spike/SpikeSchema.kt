/*
 * Filename: SpikeSchema.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

/** A column that holds the local id of a row of [table]; on the wire it holds that row's `uid`. */
internal class Ref(val column: String, val table: String)

/** A table whose rows travel between devices. [local] columns belong to this device and stay here. */
internal class SyncedTable(
    val name: String,
    val refs: List<Ref> = emptyList(),
    val local: List<String> = emptyList(),
    /** The `uid` of a new row, as SQL over the row itself. */
    val newUid: String = "lower(hex(randomblob(16)))",
    /** The column that is a local row number, if any; it never travels. */
    val localId: String? = "id",
    /** Whether a version that loses a conflict goes to the list of losers, to be restored by the person. */
    val listsLosers: Boolean = true,
)

private val ofItem = Ref("item_id", "item")

/** In the order the rows can be created: a table only references the ones before it (and itself). */
internal val SYNCED = listOf(
    SyncedTable("material", local = listOf("job_id", "analysis_job_id")),
    SyncedTable("chunk", listOf(Ref("material_id", "material"))),
    SyncedTable("topic"),
    SyncedTable(
        "generation_run",
        listOf(Ref("material_id", "material"), Ref("topic_id", "topic")),
        local = listOf("job_id") + COUNTERS,
    ),
    SyncedTable(
        "item",
        listOf(
            Ref("run_id", "generation_run"),
            Ref("topic_id", "topic"),
            Ref("chunk_id", "chunk"),
            Ref("origin_item_id", "item"),
        ),
    ),
    // A schedule is the result of a rating, and every rating stays in the history: an older one is not listed.
    SyncedTable(
        "card_state",
        listOf(ofItem),
        newUid = "(SELECT uid FROM item WHERE id = item_id)",
        localId = null,
        listsLosers = false,
    ),
    SyncedTable("review_log", listOf(ofItem)),
    SyncedTable("attempt", listOf(ofItem)),
    SyncedTable("pretest_attempt", listOf(ofItem)),
    SyncedTable("study_session", listOf(Ref("material_id", "material"), Ref("topic_id", "topic"))),
    SyncedTable("chat_message"),
    SyncedTable("image", newUid = "hash", localId = null),
)

internal fun tableNamed(name: String) = SYNCED.first { it.name == name }
