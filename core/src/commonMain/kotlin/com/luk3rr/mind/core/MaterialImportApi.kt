/*
 * Filename: MaterialImportApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.analysis.AnalysisService
import com.luk3rr.mind.core.contract.AnalyzeOutput
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialImportOutput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.ingestion.MaterialFile
import com.luk3rr.mind.core.ingestion.MaterialImportService
import com.luk3rr.mind.core.ingestion.sanitizeFilename
import com.luk3rr.mind.core.jobs.JobRunner

/** `material:import` and `material:analyze`: the work on materials that goes on in the background. */
interface MaterialImportApi {
    /** The extensions of the files that can be added here. */
    val extensions: List<String> get() = listOf("md", "markdown", "txt")

    /** The name a material gets from the name of a file, as the library lists it in `MaterialView.filename`. */
    fun storedName(raw: String): String = raw

    /** Whether web pages can be added here. */
    val readsWebPages: Boolean get() = false

    /** Adds a web page as a material; it is downloaded and read in the background. */
    suspend fun importUrl(workspaceId: Int, url: String): Result<MaterialView> = error("not available here")

    /** Adds files as materials; each one shows up as `queued` and is read in the background. */
    suspend fun importFiles(workspaceId: Int, files: List<MaterialFile>): Result<MaterialImportOutput>

    /** Where the original file of each material is on this device, by the id of the material. */
    suspend fun originals(workspaceId: Int): Result<List<Pair<Int, String>>> = Result.Ok(emptyList())

    /** Asks the model to analyze an indexed material. */
    suspend fun analyze(input: MaterialIdInput): Result<AnalyzeOutput>

    /** Waits until every background job has ended. */
    suspend fun awaitJobs()
}

internal class MaterialImportApiImpl(
    private val imports: MaterialImportService,
    private val analysis: AnalysisService,
    private val jobs: JobRunner,
    private val originalsOf: suspend (workspaceId: Int) -> Result<List<Pair<Int, String>>>,
) : MaterialImportApi {
    override val extensions get() = imports.extensions

    override fun storedName(raw: String) = sanitizeFilename(raw)

    override val readsWebPages get() = imports.readsWebPages

    override suspend fun importUrl(workspaceId: Int, url: String) = imports.importUrl(workspaceId, url)

    override suspend fun importFiles(workspaceId: Int, files: List<MaterialFile>) = imports.import(workspaceId, files)

    override suspend fun originals(workspaceId: Int) = originalsOf(workspaceId)

    override suspend fun analyze(input: MaterialIdInput) = analysis.start(input.workspaceId, input.id)

    override suspend fun awaitJobs() = jobs.awaitIdle()
}
