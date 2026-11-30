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
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.data.workspace.WorkspaceDatabase
import java.io.File

private const val OPEN_READONLY = 1
private const val OPEN_READWRITE = 2
private const val WRITER_WAIT_MS = 1_000

/** The steps of [SnapshotApplier.apply], in order; tests stop the process at one to prove nothing is left half done. */
enum class ApplyStep { CLAIM, VERIFY, CHECK, BACKUP, REPLACE }

/** How many safety copies a workspace keeps: the newest ones. */
internal const val KEEP_BACKUPS = 5

/** Deletes the oldest safety copies beyond [KEEP_BACKUPS]; one that cannot be deleted is left for the next time. */
internal fun pruneBackups(folder: File?) {
    val copies = folder?.listFiles { file -> file.name.startsWith("workspace-") && file.name.endsWith(".db") }.orEmpty()
    copies.sortedWith(compareBy({ it.lastModified() }, { it.name })).dropLast(KEEP_BACKUPS).forEach { it.delete() }
}

/** Copies a database to a new file with `VACUUM INTO`: consistent, whatever the app is doing. */
internal fun vacuumInto(source: String, target: String) {
    val connection = BundledSQLiteDriver().open(source, OPEN_READONLY)
    try {
        connection.prepare("VACUUM INTO ?").use { statement ->
            statement.bindText(1, target)
            statement.step()
        }
    } finally {
        connection.close()
    }
}

private fun SQLiteConnection.integrity(): String =
    prepare("PRAGMA integrity_check").use { if (it.step()) it.getText(0) else "no answer" }

/**
 * Replaces the database of a workspace with a downloaded snapshot (docs/sync-protocol.md, section 9). Every check
 * comes before the first change; the database that goes away is copied first; the swap is one rename.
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
        incoming.finish()
        onStep(ApplyStep.VERIFY)
        if (incoming.file.length() != manifest.dbSize || sha256Hex(incoming.file) != manifest.dbSha256) {
            throw SyncException(SyncErrorCode.HASH_MISMATCH, "The snapshot received does not match its manifest.")
        }
        onStep(ApplyStep.CHECK)
        checkAndMigrate(incoming.file, manifest)
        return replace(workspaceDir, incoming.file)
    }

    private fun checkAndMigrate(file: File, manifest: SnapshotManifest) {
        val connection = BundledSQLiteDriver().open(file.path, OPEN_READWRITE)
        try {
            problemIn(connection, manifest)?.let { throw it }
        } finally {
            connection.close()
        }
    }

    /** What is wrong with the snapshot, after bringing its schema up to date when it is older; `null` when nothing. */
    private fun problemIn(connection: SQLiteConnection, manifest: SnapshotManifest): SyncException? {
        val driver = BundledSqlDriver(connection)
        val applied = driver.appliedMigrationIds()
        return when {
            connection.integrity() != "ok" -> SyncException(
                SyncErrorCode.HASH_MISMATCH,
                "The snapshot received is damaged.",
            )

            applied.any { it !in known.workspace } ->
                SyncException(SyncErrorCode.SCHEMA_NEWER, "The snapshot is from a newer version of the app.")

            else -> {
                if (known.workspace.any { it !in applied }) {
                    MigrationRunner(driver) { isoOf(nowMs()) }.apply(GeneratedMigrations.workspace)
                }
                val database = WorkspaceDatabase(driver)
                SyncException(SyncErrorCode.HASH_MISMATCH, "The snapshot is not the one its manifest describes.")
                    .takeIf {
                        database.syncId() != manifest.syncId ||
                            database.syncVector() != manifest.vector.normalized()
                    }
            }
        }
    }

    private fun replace(workspaceDir: File, snapshot: File): AppliedSnapshot {
        val live = File(workspaceDir, "workspace.db")
        val writer = BundledSQLiteDriver().open(live.path, OPEN_READWRITE)
        try {
            writer.execSQL("PRAGMA busy_timeout = $WRITER_WAIT_MS")
            try {
                writer.execSQL("BEGIN IMMEDIATE")
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                throw SyncException(SyncErrorCode.WRITER_ACTIVE, "Another process is writing to this workspace: $error")
            }
            onStep(ApplyStep.BACKUP)
            val backup = backupFile(workspaceDir)
            vacuumInto(live.path, backup.path)
            pruneBackups(backup.parentFile)
            writer.execSQL("ROLLBACK")
            onStep(ApplyStep.REPLACE)
            writer.close()
            File(workspaceDir, "workspace.db-wal").delete()
            File(workspaceDir, "workspace.db-shm").delete()
            snapshot.replaceAtomically(live)
            return AppliedSnapshot(backup.path)
        } finally {
            writer.close()
        }
    }

    private fun backupFile(workspaceDir: File): File {
        val folder = File(workspaceDir, "sync-backups").also { it.mkdirs() }
        val stamp = isoOf(nowMs()).replace(':', '-')
        return generateSequence(0) { it + 1 }
            .map { n -> File(folder, if (n == 0) "workspace-$stamp.db" else "workspace-$stamp-$n.db") }
            .first { !it.exists() }
    }
}
