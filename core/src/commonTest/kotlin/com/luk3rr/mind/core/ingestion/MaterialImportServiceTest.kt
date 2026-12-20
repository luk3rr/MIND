/*
 * Filename: MaterialImportServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ingestion

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.TEST_NOW
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.JobRow
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.StoredChunk
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.study.MemoryWorkspace
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The materials, jobs and chunks an import writes, kept in memory. */
private class ImportedRows {
    val materials = linkedMapOf<Int, MaterialRow>()
    val jobs = linkedMapOf<Int, MutableList<String>>()
    val chunks = mutableListOf<StoredChunk>()
    var next = 0
}

private class ImportWorkspace(private val base: MemoryWorkspace, private val rows: ImportedRows) :
    WritableWorkspaceStore by base {
    override suspend fun material(id: Int): MaterialRow? = rows.materials[id]

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T = base.write {
        val outer = this
        object : WorkspaceWriter by outer {
            override fun insertJob(type: String, createdAt: String): Int {
                rows.next += 1
                rows.jobs[rows.next] = mutableListOf("queued")
                return rows.next
            }

            override fun setJobState(id: Int, state: String, at: String, errorCode: String?, errorDetail: String?) {
                rows.jobs.getValue(id) += listOfNotNull(state, errorCode, errorDetail).joinToString(":")
            }

            override fun setJobProgress(id: Int, progress: Double, message: String) {
                rows.jobs.getValue(id) += "progress $progress $message"
            }

            override fun insertMaterial(
                title: String,
                kind: String,
                filename: String,
                storedPath: String,
                sourceUrl: String?,
                createdAt: String,
            ): Int {
                rows.next += 1
                rows.materials[rows.next] = MaterialRow(
                    rows.next, title, kind, filename, storedPath, "queued", null, null, null, null, null, null,
                    sourceUrl, null, null, null, createdAt, JobRow("queued", 0.0, null, null), null, 0,
                )
                return rows.next
            }

            override fun setMaterialJob(id: Int, jobId: Int) {
                rows.materials[id] = rows.materials.getValue(id).copy(jobId = jobId)
            }

            override fun setMaterialStatus(id: Int, status: String, errorCode: String?, errorDetail: String?) {
                rows.materials[id] = rows.materials.getValue(id).copy(
                    status = status,
                    errorCode = errorCode,
                    errorDetail = errorDetail,
                )
            }

            override fun finishMaterial(
                id: Int,
                chunks: List<StoredChunk>,
                pageCount: Int?,
                ocrConfidence: Double?,
                notes: String?,
            ) {
                rows.chunks += chunks
                rows.materials[id] = rows.materials.getValue(id).copy(
                    status = "indexed",
                    pageCount = pageCount,
                    ocrConfidence = ocrConfidence,
                    errorDetail = notes,
                    chunkCount = chunks.size,
                    charCount = chunks.sumOf { it.text.length },
                )
            }
        }.block()
    }
}

private class ImportFactory(private val memory: Memory, private val rows: ImportedRows) : StoreFactory by memory {
    val written = mutableListOf<Pair<String, Int>>()

    override suspend fun openApp(dataDir: String): AppStore = memory.openApp(dataDir)

    override suspend fun openWritableApp(dataDir: String): AppWritableStore = memory.openWritableApp(dataDir)

    override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore =
        ImportWorkspace(memory.workspace, rows)

    override suspend fun openWritableWorkspace(dataDir: String, folder: String): WritableWorkspaceStore =
        ImportWorkspace(memory.workspace, rows)

    override suspend fun writeMaterialFile(dataDir: String, folder: String, storedPath: String, bytes: ByteArray) {
        written += storedPath to bytes.size
    }
}

private class PdfExtractor(val fails: Boolean = false) : MaterialExtractor {
    override fun supports(kind: String) = kind == "pdf"

    override suspend fun extract(kind: String, bytes: ByteArray, progress: (Double, String) -> Unit): Extraction {
        progress(0.5, "página 1")
        if (fails) error("corrompido")
        return Extraction(listOf(Segment("Texto da página.", page = 1)), 1, 0.9, listOf("Aviso."))
    }
}

private val NEXT = intArrayOf(0)
private val KNOWN = KnownMigrations(app = listOf("a0"), workspace = emptyList())

class MaterialImportServiceTest {
    private suspend fun core(
        rows: ImportedRows,
        extractor: MaterialExtractor? = null,
    ): Pair<DefaultCoreApi, ImportFactory> {
        val factory = ImportFactory(Memory(MemoryWorkspace()), rows)
        val ids = IdSource { "00000000-0000-4000-8000-" + (++NEXT[0]).toString().padStart(12, '0') }
        val api = DefaultCoreApi(factory, "/data", KNOWN, ids = ids, extractor = extractor) { TEST_NOW }
        assertIs<Result.Ok<*>>(api.openWorkspace(1))
        return api to factory
    }

    private fun file(name: String, text: String) = MaterialFile(name, text.encodeToByteArray())

    @Test
    fun theStoredNameOfAFileIsTheOneTheMaterialIsListedWith() = runTest {
        val (api, _) = core(ImportedRows())
        val name = "C:\\pasta\\Aula 1.MD"
        val queued = (
            api.materials.importFiles(
                1,
                listOf(file(name, "# T\ntexto")),
            ) as Result.Ok
            ).data.materials.single()
        assertEquals(queued.filename, api.materials.storedName(name))
        api.close()
    }

    @Test
    fun aMarkdownFileIsStoredQueuedAndThenReadInTheBackground() = runTest {
        val rows = ImportedRows()
        val (api, factory) = core(rows)
        val output = (api.materials.importFiles(1, listOf(file("Aula 1.MD", "# T\ntexto"))) as Result.Ok).data
        val queued = output.materials.single()
        assertEquals("queued", queued.status)
        assertEquals("Aula 1", queued.title)
        assertEquals(1, factory.written.size)
        assertTrue(factory.written.single().first.endsWith("/Aula 1.md"))
        api.materials.awaitJobs()
        val row = rows.materials.getValue(queued.id)
        assertEquals("indexed", row.status)
        assertEquals(listOf(StoredChunk(0, null, "T", "texto")), rows.chunks)
        assertEquals(listOf("queued", "running", "done"), rows.jobs.getValue(row.jobId!!))
        api.close()
    }

    @Test
    fun whatCannotBeReadFailsTheMaterialAndItsJobWithTheReason() = runTest {
        val rows = ImportedRows()
        val (api, _) = core(rows)
        api.materials.importFiles(1, listOf(MaterialFile("a.txt", byteArrayOf(0x63, 0xE9.toByte())), file("b.md", " ")))
        api.materials.awaitJobs()
        val (first, second) = rows.materials.values.toList()
        assertEquals("O arquivo não está em UTF-8.", first.errorDetail)
        assertEquals("EXTRACTION_FAILED", second.errorCode)
        assertEquals("failed", second.status)
        assertTrue(rows.jobs.getValue(second.jobId!!).last().startsWith("failed:EXTRACTION_FAILED"))
        assertTrue(rows.jobs.getValue(second.jobId).any { it.startsWith("progress 1.0") })
        api.close()
    }

    @Test
    fun filesWithAnUnknownKindOrWithoutAReaderAreRefusedWithoutBeingStored() = runTest {
        val rows = ImportedRows()
        val (api, factory) = core(rows)
        val output = (
            api.materials.importFiles(
                1,
                listOf(file("x.exe", "MZ"), file("noext", "t"), file("a.pdf", "%PDF")),
            ) as Result.Ok
            ).data
        assertTrue(output.materials.isEmpty())
        assertEquals(listOf("x.exe", "noext", "a.pdf"), output.errors.map { it.file })
        assertTrue("Formato '.exe' não suportado" in output.errors[0].message)
        assertTrue("sem extensão" in output.errors[1].message)
        assertTrue("Ainda não é possível" in output.errors[2].message)
        assertTrue(factory.written.isEmpty() && rows.materials.isEmpty())
        api.close()
    }

    @Test
    fun aReaderOfThePlatformGivesPagesConfidenceAndWarningsAndItsFailuresAreHidden() = runTest {
        val rows = ImportedRows()
        val (api, _) = core(rows, PdfExtractor())
        api.materials.importFiles(1, listOf(MaterialFile("Livro.pdf", byteArrayOf(1))))
        api.materials.awaitJobs()
        val done = rows.materials.values.single()
        assertEquals(1, done.pageCount)
        assertEquals(0.9, done.ocrConfidence)
        assertEquals("Aviso.", done.errorDetail)
        assertEquals(1, rows.chunks.single().page)
        val broken = ImportedRows()
        val (other, _) = core(broken, PdfExtractor(fails = true))
        other.materials.importFiles(1, listOf(MaterialFile("Livro.pdf", byteArrayOf(1))))
        other.materials.awaitJobs()
        val failed = broken.materials.values.single()
        assertEquals("corrompido", failed.errorDetail)
        assertTrue(broken.jobs.getValue(failed.jobId!!).last().contains("Falha inesperada ao ler o arquivo."))
        api.close()
        other.close()
    }
}
