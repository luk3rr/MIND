/*
 * Filename: GenerationWorkspace.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.FailedChunk
import com.luk3rr.mind.core.store.JobRow
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.NewDraft
import com.luk3rr.mind.core.store.NewRun
import com.luk3rr.mind.core.store.RunCounts
import com.luk3rr.mind.core.store.RunRow
import com.luk3rr.mind.core.store.SearchRow
import com.luk3rr.mind.core.store.SourceChunkRow
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.TopicName
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.study.MemoryWorkspace

internal fun material(id: Int, status: String = "indexed", analyzedAt: String? = null, subject: String? = null) =
    MaterialRow(
        id, "Material $id", "text", "m.txt", "files/$id/m.txt", status, null, null, null, null, null, null,
        null, subject, null, analyzedAt, "2026-03-01T00:00:00.000Z", null, null, 0,
    )

internal fun chunk(id: Int, materialId: Int, role: String? = null, unit: Int? = null, size: Int = 3500) =
    SourceChunkRow(
        id,
        materialId,
        "Material $materialId",
        null,
        null,
        "Trecho $id: a membrana controla a passagem. ".padEnd(size, 'x'),
        role,
        unit,
    )

/** What the tables of a generation hold, in memory. */
internal class GenerationRows {
    val materials = linkedMapOf<Int, MaterialRow>()
    val chunks = mutableListOf<SourceChunkRow>()
    val topics = linkedMapOf<Int, String>()
    val runs = linkedMapOf<Int, RunRow>()
    val jobs = linkedMapOf<Int, JobRow>()
    val drafts = mutableListOf<NewDraft>()
    var approved: List<String> = emptyList()
    var failures: List<FailedChunk> = emptyList()
    var topicChunks: List<Int> = emptyList()
    var topicTexts: List<String> = emptyList()
    var found: List<Int> = emptyList()
}

private class GenerationStoreFake(private val base: MemoryWorkspace, private val rows: GenerationRows) :
    WritableWorkspaceStore by base {
    override suspend fun material(id: Int) = rows.materials[id]

    override suspend fun sourceChunks(materialId: Int, pageFrom: Int?, pageTo: Int?) =
        rows.chunks.filter { it.materialId == materialId && (pageFrom == null || (it.page ?: 0) >= pageFrom) }

    override suspend fun sourceChunksById(ids: List<Int>) = rows.chunks.filter { it.id in ids }

    override suspend fun allTopicNames() = rows.topics.map { TopicName(it.key, it.value) }

    override suspend fun topTopicNames(limit: Int) = rows.topics.values.take(limit)

    override suspend fun topicIdByLowerName(lowerName: String) =
        rows.topics.entries.firstOrNull { it.value.lowercase() == lowerName }?.key

    override suspend fun itemPayloads(kind: String, subtype: String?) = rows.drafts
        .filter { it.kind == kind && (subtype == null || it.subtype == subtype) }.map { it.payloadJson }

    override suspend fun approvedPayloads(kind: String, materialId: Int?, topicId: Int?, limit: Int) = rows.approved

    override suspend fun failedChunks(topicId: Int) = rows.failures

    override suspend fun topicChunkIds(topicId: Int) = rows.topicChunks

    override suspend fun topicPayloads(topicId: Int, limit: Int) = rows.topicTexts

    override suspend fun search(match: String, limit: Int) =
        rows.found.map { SearchRow(it, 1, "Material 1", null, null, "", -1.0) }

    override suspend fun run(id: Int): RunRow? = rows.runs[id]?.let { row ->
        row.copy(jobProgress = rows.jobs[row.jobId]?.progress, pending = rows.drafts.count { it.runId == id })
    }

    override suspend fun activeJobs() = emptyList<Int>()

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T = base.write {
        val outer = this
        object : WorkspaceWriter by outer {
            override fun insertRun(run: NewRun): Int {
                val id = rows.runs.size + 1
                rows.runs[id] = RunRow(
                    id, run.kind, run.subtype, run.materialId, run.pageFrom, run.pageTo, run.topicId, run.model,
                    run.requested, 0, 0, 0, 0, 0, 0, 1, false, 0, 0, 0, 0.0, "queued", "[]", null, null, null,
                    run.createdAt, null, null, 0,
                )
                return id
            }

            private fun change(id: Int, edit: (RunRow) -> RunRow) {
                rows.runs[id] = edit(rows.runs.getValue(id))
            }

            override fun setRunJob(runId: Int, jobId: Int) = change(runId) { it.copy(jobId = jobId) }

            override fun setRunStatus(runId: Int, status: String) = change(runId) { it.copy(status = status) }

            override fun setRunAnalyzed(runId: Int) = change(runId) { it.copy(withAnalysis = true) }

            override fun setRunRounds(runId: Int, rounds: Int) = change(runId) { it.copy(rounds = rounds) }

            override fun finishRun(runId: Int, status: String, errorCode: String?, errorDetail: String?, at: String) =
                change(runId) {
                    it.copy(status = status, errorCode = errorCode, errorDetail = errorDetail, finishedAt = at)
                }

            override fun saveRunCounts(runId: Int, counts: RunCounts) = change(runId) {
                it.copy(
                    generated = counts.generated,
                    discardedNoSource = counts.discardedNoSource,
                    discardedInvalid = counts.discardedInvalid,
                    discardedDuplicate = counts.discardedDuplicate,
                    discardedUnsupported = counts.discardedUnsupported,
                    discardedOutOfScope = counts.discardedOutOfScope,
                    costUsd = counts.costUsd,
                    discardLog = counts.discardLog,
                )
            }

            override fun insertDraft(draft: NewDraft): Int {
                rows.drafts += draft
                return rows.drafts.size
            }

            override fun insertTopic(name: String): Int {
                val id = rows.topics.size + 1
                rows.topics[id] = name
                return id
            }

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
        }.block()
    }
}

internal class GenerationFactory(private val memory: Memory, private val rows: GenerationRows) :
    StoreFactory by memory {
    override suspend fun openApp(dataDir: String): AppStore = memory.openApp(dataDir)

    override suspend fun openWritableApp(dataDir: String): AppWritableStore = memory.openWritableApp(dataDir)

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore =
        GenerationStoreFake(memory.workspace, rows)

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore =
        GenerationStoreFake(memory.workspace, rows)
}
