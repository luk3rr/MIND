/*
 * Filename: SnapshotApplier.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.sync.AppliedSnapshot
import com.luk3rr.mind.core.sync.CLOCK_TOLERANCE_MS
import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.LogPosition
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.data.exchange.RowExchange
import com.luk3rr.mind.data.exchange.WORKSPACE_RULES
import com.luk3rr.mind.data.workspace.WorkspaceDatabase
import java.io.File

private const val OPEN_READONLY = 1
private const val OPEN_READWRITE = 2
private const val WRITER_WAIT_MS = 1_000

/** The steps of [SnapshotApplier.apply], in order; tests stop the process at one to prove nothing is left half done. */
enum class ApplyStep { CLAIM, VERIFY, CHECK, ADOPT, BACKUP, REPLACE }

private fun SQLiteConnection.integrity(): String =
    prepare("PRAGMA integrity_check").use { if (it.step()) it.getText(0) else "no answer" }

private fun damaged(message: String) = SyncException(SyncErrorCode.HASH_MISMATCH, message)

/**
 * What is done with a downloaded snapshot (docs/sync-protocol.md, section 9): it is checked, and then either read
 * whole, to be merged, or put in place of the database of a workspace just made. Every check comes before the first
 * change; the database that goes away is copied first; the swap is one rename.
 */
internal class SnapshotApplier(
    private val dataDir: String,
    private val known: KnownMigrations,
    private val nowMs: () -> Long,
    private val onStep: (ApplyStep) -> Unit,
) {
    fun apply(workspaceDir: File, manifest: SnapshotManifest, incoming: FileIncoming): AppliedSnapshot {
        onStep(ApplyStep.CLAIM)
        if (!File(dataDir, FOLDER_MARKER_FILE).isFile) {
            throw SyncException(
                SyncErrorCode.FOLDER_NOT_CLAIMED,
                "This folder was not marked as a copy of the new app.",
            )
        }
        verify(manifest, incoming)
        onStep(ApplyStep.ADOPT)
        adopt(incoming.file)
        return replace(workspaceDir, incoming.file)
    }

    /** The whole content of the snapshot, as the peer written by [readerWriter] reads it. */
    fun contentOf(manifest: SnapshotManifest, incoming: FileIncoming, readerWriter: String): ChangeBatch {
        verify(manifest, incoming)
        return writableDriver(incoming.file.path).use {
            RowExchange(it, WORKSPACE_RULES, ChangeWriter(manifest.writer, nowMs)).export(null, readerWriter)
        }
    }

    private fun verify(manifest: SnapshotManifest, incoming: FileIncoming) {
        incoming.finish()
        onStep(ApplyStep.VERIFY)
        if (incoming.file.length() != manifest.dbSize || sha256Hex(incoming.file) != manifest.dbSha256) {
            throw damaged("The snapshot received does not match its manifest.")
        }
        onStep(ApplyStep.CHECK)
        BundledSQLiteDriver().open(incoming.file.path, OPEN_READONLY).use { connection ->
            problemIn(connection, manifest)?.let { throw it }
        }
    }

    /** What is wrong with the snapshot; `null` when nothing. */
    private fun problemIn(connection: SQLiteConnection, manifest: SnapshotManifest): SyncException? {
        val driver = BundledSqlDriver(connection)
        val applied = driver.appliedMigrationIds()
        return when {
            connection.integrity() != "ok" -> damaged("The snapshot received is damaged.")

            applied.any { it !in known.workspace } ->
                SyncException(SyncErrorCode.SCHEMA_NEWER, "The snapshot is from a newer version of the app.")

            known.workspace.any { it !in applied } ->
                SyncException(SyncErrorCode.SCHEMA_DIFFERENT, "The snapshot is from an older version of the app.")

            WorkspaceDatabase(driver).syncId() != manifest.syncId ->
                damaged("The snapshot is not the one its manifest describes.")

            driver.rows("SELECT 1 FROM change WHERE stamp > ? LIMIT 1", listOf(nowMs() + CLOCK_TOLERANCE_MS)) { 1 }
                .isNotEmpty() ->
                SyncException(
                    SyncErrorCode.CLOCK_SKEW,
                    "Chegou uma mudança com data no futuro. Confira a data e a hora nos dois aparelhos",
                )

            else -> null
        }
    }

    /** Makes the copy a log of this data folder, born where the one it was taken from stood. */
    private fun adopt(file: File) {
        writableDriver(file.path).use { driver ->
            val source = driver.rows("SELECT log_id, (SELECT last_seq FROM writer) FROM sync_log") {
                with(Columns(it)) { LogPosition(checkNotNull(text()), checkNotNull(long())) }
            }.firstOrNull() ?: throw damaged("The snapshot received does not say which log it comes from.")
            RowExchange(driver, WORKSPACE_RULES, ChangeWriter(writerId(dataDir), nowMs)).adopt(source)
        }
        // The copy becomes one file again, since it is moved alone.
        makeSingleFile(file.path)
    }

    private fun replace(workspaceDir: File, snapshot: File): AppliedSnapshot {
        val live = File(workspaceDir, "workspace.db")
        BundledSQLiteDriver().open(live.path, OPEN_READWRITE).use { writer ->
            writer.execSQL("PRAGMA busy_timeout = $WRITER_WAIT_MS")
            try {
                writer.execSQL("BEGIN IMMEDIATE")
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                throw SyncException(SyncErrorCode.WRITER_ACTIVE, "Another process is writing to this workspace: $error")
            }
            onStep(ApplyStep.BACKUP)
            val backup = newSyncBackup(workspaceDir.path, isoOf(nowMs()))
            vacuumInto(live.path, backup)
            pruneSyncBackups(workspaceDir.path)
            writer.execSQL("ROLLBACK")
            onStep(ApplyStep.REPLACE)
            writer.close()
            File(workspaceDir, "workspace.db-wal").delete()
            File(workspaceDir, "workspace.db-shm").delete()
            snapshot.replaceAtomically(live)
            return AppliedSnapshot(backup)
        }
    }
}
