/*
 * Filename: PlanningBackupApi.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanningBackup
import com.luk3rr.mind.core.planning.PlanningImport
import com.luk3rr.mind.core.planning.PlanningImported
import com.luk3rr.mind.core.planning.PlanningImporter

/** The backup of the planning, a file of its own apart from those of the workspaces. */
interface PlanningBackupApi {
    /** The name offered for the file of the backup, such as `mind-planejamento-2026-11-14.zip`. */
    suspend fun backupFileName(): Result<String> = unavailable()

    /** Writes the backup of the planning to [sink]. */
    suspend fun exportBackup(sink: ByteSink): Result<EmptyOutput> = unavailable()

    /** Examines the backup in [source] and says what it would bring and replace; nothing changes yet. */
    suspend fun prepareImport(source: ByteSource): Result<PlanningImport> = unavailable()

    /** Puts the examined backup in the place of the planning, keeping a copy of the one there was. */
    suspend fun confirmImport(): Result<PlanningImported> = unavailable()

    /** Gives up the examined backup. */
    suspend fun cancelImport(): Result<EmptyOutput> = unavailable()
}

internal class PlanningBackupApiImpl(private val backup: PlanningBackup, private val importer: PlanningImporter) :
    PlanningBackupApi {
    override suspend fun backupFileName() = backup.fileName()

    override suspend fun exportBackup(sink: ByteSink) = backup.export(sink)

    override suspend fun prepareImport(source: ByteSource) = importer.prepare(source)

    override suspend fun confirmImport() = importer.confirm()

    override suspend fun cancelImport() = importer.cancel()
}
