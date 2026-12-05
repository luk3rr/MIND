/*
 * Filename: PlanningBackupApi.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanningBackup

/** The backup of the planning, a file of its own apart from those of the workspaces. */
interface PlanningBackupApi {
    /** The name offered for the file of the backup, such as `mind-planejamento-2026-11-14.zip`. */
    suspend fun backupFileName(): Result<String> = unavailable()

    /** Writes the backup of the planning to [sink]. */
    suspend fun exportBackup(sink: ByteSink): Result<EmptyOutput> = unavailable()
}

internal class PlanningBackupApiImpl(private val backup: PlanningBackup) : PlanningBackupApi {
    override suspend fun backupFileName() = backup.fileName()

    override suspend fun exportBackup(sink: ByteSink) = backup.export(sink)
}
