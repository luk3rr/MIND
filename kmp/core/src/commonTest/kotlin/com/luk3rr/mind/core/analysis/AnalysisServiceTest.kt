/*
 * Filename: AnalysisServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.analysis

import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.TEST_NOW
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.jobs.JobRunner
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.Completion
import com.luk3rr.mind.core.llm.FakeBook
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.llm.Usage
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.ChunkRow
import com.luk3rr.mind.core.store.JobRow
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private fun material(id: Int, status: String, chunks: Int) = MaterialRow(
    id, "M$id", "text", "m.txt", "files/$id/m.txt", status, null, null, null, null, null, null,
    null, null, null, null, "2026-03-01T00:00:00.000Z", null, null, chunks,
)

private class Rows {
    val materials = linkedMapOf(
        1 to material(1, "indexed", 14),
        2 to material(2, "queued", 0),
        3 to material(3, "indexed", 0),
    )
    val chunks = MutableList(14) { ChunkRow(it + 1, 1, it, null, null, "texto $it", null, null, null) }
    val jobs = linkedMapOf<Int, JobRow>()

    fun view(id: Int) = materials[id]?.let { it.copy(analysisJob = jobs[it.jobId]) }
}

private class AnalysisWorkspace(private val base: MemoryWorkspace, private val rows: Rows) :
    WritableWorkspaceStore by base {
    override suspend fun material(id: Int): MaterialRow? = rows.view(id)

    override suspend fun chunks(materialId: Int, offset: Int, limit: Int, role: String?) =
        rows.chunks.filter { it.materialId == materialId }

    override suspend fun activeJobs() = rows.jobs.filterValues { it.state in setOf("queued", "running") }.keys.toList()

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T = base.write {
        val outer = this
        object : WorkspaceWriter by outer {
            override fun insertJob(type: String, createdAt: String): Int {
                val id = rows.jobs.size + 1
                rows.jobs[id] = JobRow("queued", 0.0, null, null)
                return id
            }

            override fun setJobState(id: Int, state: String, at: String, errorCode: String?, errorDetail: String?) {
                rows.jobs[id] = rows.jobs.getValue(id).copy(state = state, errorCode = errorCode)
            }

            override fun setJobProgress(id: Int, progress: Double, message: String) {
                rows.jobs[id] = rows.jobs.getValue(id).copy(progress = progress)
            }

            // The material keeps the analysis job in `jobId` here, which is all the view needs.
            override fun setAnalysisJob(materialId: Int, jobId: Int) {
                rows.materials[materialId] = rows.materials.getValue(materialId).copy(jobId = jobId, analyzedAt = null)
            }

            override fun updateChunk(id: Int, role: String?, startsUnit: Int?) {
                rows.chunks[id - 1] = rows.chunks[id - 1].copy(role = role, startsUnit = startsUnit)
            }

            override fun setChunkClass(chunkId: Int, role: String?, startsUnit: Boolean, unit: Int) {
                rows.chunks[chunkId - 1] = rows.chunks[chunkId - 1].copy(role = role, unit = unit)
            }

            override fun finishAnalysis(materialId: Int, subject: String?, at: String) {
                rows.materials[materialId] =
                    rows.materials.getValue(materialId).copy(subjectInferred = subject, analyzedAt = at)
            }
        }.block()
    }
}

private class AnalysisFactory(private val memory: Memory, private val rows: Rows) : StoreFactory by memory {
    override suspend fun openApp(dataDir: String): AppStore = memory.openApp(dataDir)

    override suspend fun openWritableApp(dataDir: String): AppWritableStore = memory.openWritableApp(dataDir)

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore =
        AnalysisWorkspace(memory.workspace, rows)

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore =
        AnalysisWorkspace(memory.workspace, rows)
}

/** Calls every excerpt a concept; fails the windows numbered in [failing] while [failures] last. */
private class Classifying(
    var failures: Int = 0,
    val failing: Int = 2,
    val broken: Boolean = false,
    /** Holds every answer back until it is completed, so a job stays in progress for as long as a test needs. */
    val gate: CompletableDeferred<Unit>? = null,
) : LlmProvider {
    override val name = "classifying"
    override val requiresConsent = true
    val asked = mutableListOf<Int>()

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        val prompt = messages.last().content
        val number = prompt.substringAfter("Window ").substringBefore(" ").toInt()
        asked += number
        gate?.await()
        check(!broken) { "boom" }
        if (number == failing && failures > 0) {
            failures -= 1
            throw LlmException(ErrorCode.PROVIDER_ERROR, "fora do ar")
        }
        val size = prompt.split("[excerpt ").size - 1
        val answer = buildJsonObject {
            put("subject", "Assunto $number")
            put(
                "chunks",
                buildJsonArray {
                    repeat(size) {
                        add(
                            buildJsonObject {
                                put("index", it)
                                put("role", "concept")
                                put("starts_unit", false)
                            },
                        )
                    }
                },
            )
        }
        return Completion(parse(answer), Usage(1, 1, null))
    }
}

class AnalysisServiceTest {
    private class Setup(val service: AnalysisService, val jobs: JobRunner, val stores: OpenWorkspaces)

    private suspend fun setup(rows: Rows, provider: LlmProvider, book: FakeBook = FakeBook()): Setup {
        val factory = AnalysisFactory(Memory(MemoryWorkspace()), rows)
        val stores = OpenWorkspaces(factory, "/data", KnownMigrations(listOf("a0"), emptyList()))
        val opened = stores.openChecked(WorkspaceRow(1, "One", "one", "2026-01-01T00:00:00.000Z"), true)
        assertIs<Result.Ok<*>>(opened)
        val jobs = JobRunner(stores) { TEST_NOW }
        return Setup(AnalysisService(stores, jobs, provider, book) { TEST_NOW }, jobs, stores)
    }

    @Test
    fun aMaterialIsReadInWindowsAndEveryChunkGetsARoleAndAUnit() = runTest {
        val rows = Rows()
        val provider = Classifying(failures = 2)
        val setup = setup(rows, provider)
        val queued = (setup.service.start(1, 1) as Result.Ok).data
        assertEquals(true, queued.started)
        setup.jobs.awaitIdle()
        assertEquals(listOf(1, 2, 2, 2), provider.asked.sorted())
        assertEquals("done", rows.jobs.getValue(1).state)
        assertEquals("Assunto 1", rows.materials.getValue(1).subjectInferred)
        assertEquals(List(14) { "concept" }, rows.chunks.map { it.role })
        assertEquals(List(14) { 1 }, rows.chunks.map { it.unit })
        assertEquals(AnalysisState.DONE, (setup.service.start(1, 3) as Result.Ok).data.analysis.state)
    }

    @Test
    fun aWindowThatKeepsFailingFailsTheJobAndTheNextTryAsksOnlyWhatIsMissing() = runTest {
        val rows = Rows()
        val provider = Classifying(failures = 3)
        val setup = setup(rows, provider)
        setup.service.start(1, 1)
        setup.jobs.awaitIdle()
        assertEquals("PROVIDER_ERROR", rows.jobs.getValue(1).errorCode)
        assertNull(rows.materials.getValue(1).analyzedAt)
        assertEquals(12, rows.chunks.count { it.role != null })
        rows.chunks[12] = rows.chunks[12].copy(role = null)
        provider.asked.clear()
        setup.service.start(1, 1)
        setup.jobs.awaitIdle()
        assertEquals(listOf(1, 2), provider.asked.sorted())
        assertEquals("done", rows.jobs.getValue(2).state)
    }

    @Test
    fun anAnalysisInProgressIsNotQueuedAgainAndAnUnexpectedErrorIsInternal() = runTest {
        val rows = Rows()
        val gate = CompletableDeferred<Unit>()
        val setup = setup(rows, Classifying(broken = true, gate = gate))
        setup.service.start(1, 1)
        val again = (setup.service.start(1, 1) as Result.Ok).data
        gate.complete(Unit)
        setup.jobs.awaitIdle()
        assertEquals(false, again.started)
        assertEquals(1, rows.jobs.size)
        assertEquals("INTERNAL_ERROR", rows.jobs.getValue(1).errorCode)
    }

    @Test
    fun whatCannotBeAnalyzedIsRefusedAndAnAutomaticAnalysisStaysQuiet() = runTest {
        val rows = Rows()
        val setup = setup(rows, Classifying(), FakeBook(key = false))
        assertEquals(ErrorCode.MATERIAL_NOT_FOUND, (setup.service.start(1, 9) as Result.Fail).error.code)
        assertEquals(ErrorCode.VALIDATION_ERROR, (setup.service.start(1, 2) as Result.Fail).error.code)
        assertEquals(ErrorCode.PROVIDER_KEY_MISSING, (setup.service.start(1, 1) as Result.Fail).error.code)
        assertEquals(false, (setup.service.start(1, 1, automatic = true) as Result.Ok).data.started)
        assertEquals(false, (setup.service.start(1, 3) as Result.Ok).data.started)
        assertEquals("2026-03-10T15:00:00.000Z", rows.materials.getValue(3).analyzedAt)
        assertEquals(emptyMap<Int, JobRow>(), rows.jobs.toMap())
    }

    @Test
    fun jobsLeftActiveByAnEarlierRunAreMarkedInterruptedOnce() = runTest {
        val rows = Rows()
        rows.jobs[1] = JobRow("running", 0.5, null, null)
        val setup = setup(rows, Classifying())
        setup.jobs.recover(1)
        assertEquals(JobRow("failed", 0.5, "INTERRUPTED", null), rows.jobs.getValue(1))
        rows.jobs[2] = JobRow("queued", 0.0, null, null)
        setup.jobs.recover(1)
        assertEquals("queued", rows.jobs.getValue(2).state)
        setup.jobs.close()
    }
}
