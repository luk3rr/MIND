/*
 * Filename: BackupApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.backup.BackupService
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo

/** The backup of a workspace: `workspace:export` and `workspace:import`. */
interface BackupApi {
    /** The name offered for the file of the backup, such as `mind-biologia-2026-11-14.zip`. */
    suspend fun fileName(workspaceId: Int): Result<String>

    /** Writes the backup of the workspace to [sink]. */
    suspend fun export(workspaceId: Int, sink: ByteSink): Result<EmptyOutput>

    /** Makes a new workspace from the backup in [source]; the name gets a suffix when it is already taken. */
    suspend fun import(source: ByteSource): Result<WorkspaceInfo>
}

internal class BackupApiImpl(private val service: BackupService) : BackupApi {
    override suspend fun fileName(workspaceId: Int) = service.fileName(workspaceId)

    override suspend fun export(workspaceId: Int, sink: ByteSink) = service.export(workspaceId, sink)

    override suspend fun import(source: ByteSource) = service.import(source)
}
