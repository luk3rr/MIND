/*
 * Filename: ScriptedBackup.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.BackupApi
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.fail

/** A backup that writes a few bytes and imports whatever it reads as a workspace; it remembers what it was asked. */
class ScriptedBackup(private val refuse: String? = null) : BackupApi {
    val calls = mutableListOf<String>()

    override suspend fun fileName(workspaceId: Int): Result<String> = Result.Ok("mind-biologia-2026-03-10.zip")

    override suspend fun export(workspaceId: Int, sink: ByteSink): Result<EmptyOutput> {
        calls += "export:$workspaceId"
        if (refuse != null) return fail(ErrorCode.OPEN_FAILED, refuse)
        sink.write("zip".encodeToByteArray(), 3)
        return Result.Ok(EmptyOutput())
    }

    override suspend fun import(source: ByteSource): Result<WorkspaceInfo> {
        val buffer = ByteArray(16)
        val read = source.read(buffer)
        calls += "import:$read"
        return if (refuse != null) {
            fail(ErrorCode.ARCHIVE_INVALID, refuse)
        } else {
            Result.Ok(WorkspaceInfo(9, "Biologia (importado)", "2026-03-10T15:00:00.000Z"))
        }
    }
}
