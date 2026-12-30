/*
 * Filename: library/MaterialViews.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.AnalysisInfo
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.SubjectInfo
import com.luk3rr.mind.core.contract.SubjectSource
import com.luk3rr.mind.core.listing.NaturalOrder
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.text.collapseSpaces

private const val MONTHLY_LIMIT = "MONTHLY_LIMIT_REACHED"
private val ACTIVE_IMPORT = setOf("queued", "importing")
private val ACTIVE_JOB = setOf("queued", "running")

/** The subject the prompts name: what the person said, else what the analysis found, else the title. */
internal fun subjectOf(row: MaterialRow): SubjectInfo {
    val informed = collapseSpaces(row.subjectUser.orEmpty()).ifEmpty { null }
    val inferred = collapseSpaces(row.subjectInferred.orEmpty()).ifEmpty { null }
    return when {
        informed != null -> SubjectInfo(informed, SubjectSource.INFORMED, informed, inferred)
        inferred != null -> SubjectInfo(inferred, SubjectSource.INFERRED, informed, inferred)
        else -> SubjectInfo(row.title, SubjectSource.TITLE, informed, inferred)
    }
}

/** The state of the analysis, worked out from its end and from its job, never stored. */
internal fun analysisOf(row: MaterialRow): AnalysisInfo {
    fun info(state: AnalysisState, progress: Double? = null, code: String? = null, detail: String? = null) =
        AnalysisInfo(state, progress, code, detail, row.analyzedAt)

    val job = row.analysisJob
    return when {
        row.analyzedAt != null -> info(AnalysisState.DONE)

        job == null -> info(AnalysisState.NONE)

        job.state in ACTIVE_JOB -> info(AnalysisState.ANALYZING, progress = job.progress)

        job.state == "failed" ->
            info(
                if (job.errorCode == MONTHLY_LIMIT) AnalysisState.PAUSED else AnalysisState.FAILED,
                code = job.errorCode,
                detail = job.errorDetail,
            )

        job.state == "cancelled" -> info(AnalysisState.FAILED, code = "CANCELLED", detail = "A análise foi cancelada.")

        else -> info(AnalysisState.NONE)
    }
}

/** A material as the screens show it, with the progress of an import that is still going. */
internal fun viewOf(row: MaterialRow, pretestEligible: Int? = null): MaterialView {
    val importing = row.status in ACTIVE_IMPORT && row.jobId != null
    return MaterialView(
        id = row.id,
        title = row.title,
        kind = row.kind,
        filename = row.filename,
        status = row.status,
        pageCount = row.pageCount,
        charCount = row.charCount,
        ocrConfidence = row.ocrConfidence,
        jobId = row.jobId,
        errorCode = row.errorCode,
        errorDetail = row.errorDetail,
        createdAt = row.createdAt,
        sourceUrl = row.sourceUrl,
        subject = subjectOf(row),
        analysis = analysisOf(row),
        progress = if (importing) row.importJob?.progress else null,
        chunkCount = row.chunkCount,
        pretestEligible = pretestEligible,
        tags = row.tags.sortedWith(NaturalOrder),
        lastPage = row.lastPage?.takeIf { row.kind == "pdf" }?.let { page ->
            row.pageCount?.let { page.coerceIn(1, it) } ?: page
        },
        read = row.read && row.kind == "pdf",
    )
}

/** The tags in use, one spelling of each (without regard to case), alphabetical. */
internal fun tagsInUse(rows: List<MaterialRow>): List<String> =
    rows.flatMap { it.tags }.distinctBy { it.lowercase() }.sortedWith(NaturalOrder)
