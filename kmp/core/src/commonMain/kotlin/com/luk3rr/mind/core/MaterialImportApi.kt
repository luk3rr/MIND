/*
 * Filename: MaterialImportApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.MaterialImportOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.ingestion.MaterialImportService

/** `material:import`: adds files as materials; each one is read in the background and shows up as `queued`. */
interface MaterialImportApi {
    suspend fun importFiles(workspaceId: Int, files: List<MaterialFile>): Result<MaterialImportOutput>

    /** Waits until every file that was added has been read (or has failed). */
    suspend fun awaitImports()
}

internal class MaterialImportApiImpl(private val service: MaterialImportService) : MaterialImportApi {
    override suspend fun importFiles(workspaceId: Int, files: List<MaterialFile>) = service.import(workspaceId, files)

    override suspend fun awaitImports() = service.awaitIdle()
}
