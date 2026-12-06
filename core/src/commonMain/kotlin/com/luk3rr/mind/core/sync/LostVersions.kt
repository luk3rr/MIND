/*
 * Filename: LostVersions.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** The kinds of things whose lost versions the app shows: the ones it knows how to bring back safely. */
private val SHOWN = setOf(
    HistoryKind.TOPIC,
    HistoryKind.FOLDER,
    HistoryKind.MATERIAL,
    HistoryKind.CARD,
    HistoryKind.QUESTION,
    HistoryKind.TASK,
    HistoryKind.COLLECTION,
)

/** Columns that say how a row is kept, not what it says; they are not what changed. */
private val BOOKKEEPING = setOf("deleted_at", "merged_into", "updated_at")

/**
 * A version that lost to a concurrent one. [place] is where it lives (a workspace, the planning or the collections);
 * [deviceName] is who wrote it; [changed] are the columns in which it differs from what is there now (empty when the
 * row is not there any more).
 */
data class LostVersion(
    val key: String,
    val syncId: String,
    val entity: String,
    val uid: String,
    val place: String,
    val kind: HistoryKind,
    val name: String,
    val deviceName: String,
    val wroteAtMs: Long,
    val replacedAtMs: Long,
    val changed: List<String>,
)

/** The lost versions, newest first, and the time they were read at. */
data class LostList(val nowMs: Long, val versions: List<LostVersion>)

/** The lost versions of one database, as the screen lists them; those the app cannot bring back are left out. */
internal fun lostVersionsOf(
    rows: List<LostRow>,
    syncId: String,
    place: String,
    ownWriter: String,
    deviceNameOf: (writer: String) -> String,
): List<LostVersion> = rows.mapNotNull { row ->
    val kind = kindOf(row.version)?.takeIf { it in SHOWN } ?: return@mapNotNull null
    val name = nameOf(kind, row.version) ?: return@mapNotNull null
    val current = row.current?.values.orEmpty()
    val changed = row.version.values.filter { (column, value) -> column !in BOOKKEEPING && current[column] != value }
    LostVersion(
        key = "$syncId:${row.version.entity}:${row.version.uid}:${row.replacedAtMs}",
        syncId = syncId,
        entity = row.version.entity,
        uid = row.version.uid,
        place = place,
        kind = kind,
        name = name,
        deviceName = if (row.version.device == ownWriter) "este aparelho" else deviceNameOf(row.version.device),
        wroteAtMs = row.version.stamp,
        replacedAtMs = row.replacedAtMs,
        changed = changed.keys.toList(),
    )
}
