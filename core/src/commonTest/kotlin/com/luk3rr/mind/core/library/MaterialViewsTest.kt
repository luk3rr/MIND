/*
 * Filename: MaterialViewsTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.SubjectSource
import com.luk3rr.mind.core.store.JobRow
import com.luk3rr.mind.core.store.MaterialRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun row(
    status: String = "indexed",
    jobId: Int? = null,
    importJob: JobRow? = null,
    analysisJob: JobRow? = null,
    analyzedAt: String? = null,
    subjectUser: String? = null,
    subjectInferred: String? = null,
) = MaterialRow(
    1, "Título", "pdf", "a.pdf", "files/a/a.pdf", status, null, null, null, jobId, null, null, null,
    subjectUser, subjectInferred, analyzedAt, "2026-03-10T15:00:00.000Z", importJob, analysisJob, 3,
)

class MaterialViewsTest {
    @Test
    fun theSubjectIsWhatThePersonSaidThenWhatTheAnalysisFoundThenTheTitle() {
        assertEquals(SubjectSource.TITLE, subjectOf(row()).source)
        assertEquals("Biologia", subjectOf(row(subjectInferred = " Biologia ")).value)
        val informed = subjectOf(row(subjectUser = "  Citologia   geral ", subjectInferred = "Biologia"))
        assertEquals("Citologia geral", informed.value)
        assertEquals(SubjectSource.INFORMED, informed.source)
        assertEquals("Biologia", informed.inferred)
    }

    @Test
    fun theAnalysisIsWorkedOutFromItsJobAndNeverStored() {
        assertEquals(AnalysisState.NONE, analysisOf(row()).state)
        assertEquals(
            AnalysisState.DONE,
            analysisOf(row(analyzedAt = "x", analysisJob = JobRow("failed", 1.0, "E", null))).state,
        )
        val running = analysisOf(row(analysisJob = JobRow("running", 0.4, null, null)))
        assertEquals(AnalysisState.ANALYZING, running.state)
        assertEquals(0.4, running.progress)
        assertEquals(
            AnalysisState.PAUSED,
            analysisOf(row(analysisJob = JobRow("failed", 0.5, "MONTHLY_LIMIT_REACHED", "x"))).state,
        )
        assertEquals(
            AnalysisState.FAILED,
            analysisOf(row(analysisJob = JobRow("failed", 0.5, "INTERRUPTED", "x"))).state,
        )
        assertEquals("CANCELLED", analysisOf(row(analysisJob = JobRow("cancelled", 0.2, null, null))).errorCode)
        assertEquals(AnalysisState.NONE, analysisOf(row(analysisJob = JobRow("done", 1.0, null, null))).state)
    }

    @Test
    fun anImportThatIsStillGoingShowsItsProgress() {
        val job = JobRow("running", 0.25, null, null)
        assertEquals(0.25, viewOf(row(status = "importing", jobId = 7, importJob = job)).progress)
        assertNull(viewOf(row(status = "indexed", jobId = 7, importJob = job)).progress)
        assertNull(viewOf(row(status = "importing")).progress)
    }

    @Test
    fun theLastPageReadIsShownForAPdfInsideItsPages() {
        val read = row().copy(pageCount = 10, lastPage = 4)
        assertEquals(4, viewOf(read).lastPage)
        assertEquals(10, viewOf(read.copy(lastPage = 30)).lastPage)
        assertNull(viewOf(read.copy(lastPage = null)).lastPage)
        assertNull(viewOf(read.copy(kind = "docx")).lastPage)
    }

    @Test
    fun aSearchQueryBecomesQuotedTermsJoinedByOr() {
        assertEquals("\"célula\" OR \"energia\"", matchQuery("  célula, energia! "))
        assertNull(matchQuery("?!..."))
        assertEquals(32, matchQuery((1..40).joinToString(" ") { "t$it" })?.split(" OR ")?.size)
        assertEquals("\"rochas\" OR \"ígneas\" OR \"OR\"", matchQuery("rochas \"ígneas\" OR"))
    }

    @Test
    fun theTagsAreListedInTheNaturalOrderOfTheirNames() {
        val tagged = row().copy(tags = listOf("Aula 10", "aula 2", "Ética", "1"))
        assertEquals(listOf("1", "aula 2", "Aula 10", "Ética"), tagsInUse(listOf(tagged)))
        assertEquals(listOf("1", "aula 2", "Aula 10", "Ética"), viewOf(tagged).tags)
    }
}
