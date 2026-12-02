/*
 * Filename: GenerationServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.GenerationApiImpl
import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.TEST_NOW
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.GenerationRequest
import com.luk3rr.mind.core.contract.GenerationRunInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.jobs.JobRunner
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.Completion
import com.luk3rr.mind.core.llm.FakeBook
import com.luk3rr.mind.core.llm.LlmException
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.llm.Usage
import com.luk3rr.mind.core.store.FailedChunk
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private val EXCERPT = Regex("\\[excerpt (\\d+) \\|")

/** Writes one item per excerpt, citing its beginning, and approves everything it reviews. */
private class Writer : LlmProvider {
    override val name = "writer"
    override val requiresConsent = true
    val prompts = mutableListOf<String>()
    var fail: String? = null
    var onCall: suspend () -> Unit = {}

    private fun items(schema: String, prompt: String): JsonElement = buildJsonObject {
        val ids = EXCERPT.findAll(prompt).map { it.groupValues[1].toInt() }.toList()
        putJsonArray(if (schema == "CardBatch") "cards" else "questions") {
            for (id in ids) {
                addJsonObject {
                    put("topic", "Membranas")
                    putJsonObject("source") {
                        put("chunk_id", id)
                        put("quote", "Trecho $id: a membrana controla")
                    }
                    if (schema == "CardBatch") {
                        put("subtype", "qa")
                        put("front", "O que controla a passagem $id (${prompts.size})?")
                        put("back", "A membrana.")
                    } else {
                        put("subtype", "multiple_choice")
                        put("statement", "Quanto é 100 mais $id (${prompts.size})?")
                        put("answer", "A")
                        put("explanation", "Soma.")
                        putJsonArray("options") {
                            "ABCD".forEachIndexed { index, key ->
                                addJsonObject {
                                    put("key", key.toString())
                                    put("text", "${100 + id + index * 10}")
                                    put("why", "conta")
                                    put("value", 100 + id + index * 10)
                                }
                            }
                        }
                        putJsonObject("calculation") {
                            put("expression", "100 + $id")
                            put("decimals", 0)
                        }
                    }
                }
            }
        }
    }

    private fun verdicts(flag: String, count: Int): JsonElement = buildJsonObject {
        putJsonArray("verdicts") {
            repeat(count) {
                addJsonObject {
                    put("index", it)
                    put(flag, true)
                }
            }
        }
    }

    override suspend fun <T> complete(
        messages: List<Message>,
        schema: JsonObject,
        options: CompleteOptions,
        parse: (JsonElement) -> T,
    ): Completion<T> {
        val prompt = messages.last().content
        prompts += prompt
        onCall()
        fail?.let { if (it in prompt) throw LlmException(ErrorCode.PROVIDER_ERROR, "fora do ar") }
        val answer = when (options.schemaName) {
            "JudgeBatch" -> verdicts("supported", prompt.split("[question ").size - 1)
            "RelevanceBatch" -> verdicts("in_scope", prompt.split("[card ").size - 1)
            else -> items(options.schemaName, prompt)
        }
        return Completion(parse(answer), Usage(1, 1, 0.25))
    }
}

private class Setup(val api: GenerationApiImpl, val jobs: JobRunner, val rows: GenerationRows, val writer: Writer)

private suspend fun setup(rows: GenerationRows, book: FakeBook = FakeBook()): Setup {
    val factory = GenerationFactory(Memory(MemoryWorkspace()), rows)
    val stores = OpenWorkspaces(factory, "/data", KnownMigrations(listOf("a0"), emptyList()))
    assertIs<Result.Ok<*>>(stores.openChecked(WorkspaceRow(1, "One", "one", "2026-01-01T00:00:00.000Z"), true))
    val jobs = JobRunner(stores) { TEST_NOW }
    val writer = Writer()
    val service = GenerationService(stores, jobs, writer, book, TextNormalizer.None) { TEST_NOW }
    return Setup(GenerationApiImpl(stores, service), jobs, rows, writer)
}

private fun rows(chunks: Int = 3) = GenerationRows().apply {
    materials[1] = material(1)
    materials[2] = material(2, status = "queued")
    materials[3] = material(3, analyzedAt = "2026-03-01T00:00:00.000Z", subject = " Biologia   celular ")
    repeat(chunks) { this.chunks += chunk(it + 1, 1) }
    this.chunks += chunk(50, 3, "motivating_text", 1, 100)
    this.chunks += chunk(51, 3, "exam_question", 1, 100)
    this.chunks += chunk(52, 3, "other", 2, 100)
}

private fun cards(quantity: Int = 5, material: Int? = 1, topic: Int? = null) =
    GenerationRequest(1, "qa", quantity, "card", materialId = material, topicId = topic)

private fun questions(profile: String = "calculation_4", material: Int = 1) =
    GenerationRequest(1, profile, 3, "question", materialId = material)

private fun Result<*>.refusal() = assertIs<Result.Fail>(this).error

class GenerationServiceTest {
    @Test
    fun aRunStoresTheItemsThatPassAsDraftsAndEndsAsDone() = runTest {
        val setup = setup(rows())
        val queued = setup.api.start(cards(quantity = 15).copy(topicName = " Célula ")).data()
        assertEquals("queued", queued.status)
        setup.jobs.awaitIdle()
        val run = setup.api.get(GenerationRunInput(1, queued.id)).data()
        assertEquals("done", run.status)
        assertEquals(3, run.generated)
        assertEquals(3, run.pending)
        assertEquals(1.5, run.costUsd, 1e-9)
        assertEquals(listOf(1, 1, 1), setup.rows.drafts.map { it.topicId })
        assertEquals("Célula", setup.rows.topics[1])
        assertEquals("done", setup.rows.jobs.getValue(1).state)
        assertEquals(false, setup.api.cancel(GenerationRunInput(1, queued.id)).data().cancelled)
    }

    @Test
    fun aShortRoundIsFollowedByAnotherOverTheContentNotUsed() = runTest {
        val setup = setup(rows(chunks = 8))
        setup.api.start(cards(quantity = 8))
        setup.jobs.awaitIdle()
        val run = setup.rows.runs.getValue(1)
        assertEquals(2, run.rounds)
        assertEquals(4, run.generated)
        assertEquals(setup.rows.drafts.size, setup.rows.drafts.map { it.chunkId }.toSet().size)
    }

    @Test
    fun calculationQuestionsKeepTheArithmeticTheAppChecked() = runTest {
        val setup = setup(rows())
        setup.api.start(questions())
        setup.jobs.awaitIdle()
        val draft = setup.rows.drafts.first()
        assertTrue("Conta conferida pelo app: 100 + 2 = 102" in draft.payloadJson, draft.payloadJson)
        assertTrue("\"result\":102" in draft.payloadJson, draft.payloadJson)
    }

    @Test
    fun anAnalyzedMaterialIsCutByUnitAndItsContextIsNeverASource() = runTest {
        val setup = setup(rows())
        val estimate = setup.api.estimate(questions("multiple_choice_4", material = 3)).data()
        assertEquals(true, estimate.onlyQuestions)
        assertEquals(2, estimate.chunks)
        setup.api.start(questions("calculation_4", material = 3))
        setup.jobs.awaitIdle()
        assertTrue("Subject of the material: Biologia celular." in setup.writer.prompts.first())
        assertTrue("[context 50 |" in setup.writer.prompts.first())
        assertEquals(true, setup.rows.runs.getValue(1).withAnalysis)
        assertEquals(listOf(51), setup.rows.drafts.map { it.chunkId })
        assertEquals(ErrorCode.VALIDATION_ERROR, setup.api.estimate(cards(material = 3)).refusal().code)
    }

    @Test
    fun aTopicIsTrainedWithTheChunksThePersonFailed() = runTest {
        val rows = rows(chunks = 4).apply {
            topics[1] = "Membranas"
            failures = listOf(FailedChunk(3, 1), FailedChunk(2, 1), FailedChunk(3, 1))
            found = listOf(4, 3)
            topicChunks = listOf(1)
            topicTexts = listOf("""{"front":"Pergunta antiga?\nmais"}""", """{"statement":"  "}""")
        }
        val setup = setup(rows)
        setup.api.start(cards(quantity = 1, material = null, topic = 1))
        setup.jobs.awaitIdle()
        val prompt = setup.writer.prompts.first()
        assertEquals(listOf(3), EXCERPT.findAll(prompt).map { it.groupValues[1].toInt() }.toList())
        assertTrue("(do not repeat them):\n- Pergunta antiga?" in prompt, prompt)
        assertEquals(listOf(1), setup.rows.drafts.map { it.topicId })
    }

    @Test
    fun aFailingBatchLeavesTheOthersAndTheRunPartial() = runTest {
        val setup = setup(rows())
        setup.writer.fail = "Trecho 2:"
        setup.api.start(cards(quantity = 15))
        setup.jobs.awaitIdle()
        val run = setup.rows.runs.getValue(1)
        assertEquals("partial", run.status)
        assertEquals("PROVIDER_ERROR", run.errorCode)
        assertEquals("fora do ar", run.errorDetail)
        assertEquals(2, run.generated)
        assertEquals("failed", setup.rows.jobs.getValue(1).state)
    }

    @Test
    fun cancellingStopsTheBatchesThatHaveNotStarted() = runTest {
        val setup = setup(rows(chunks = 8))
        var cancelled = false
        setup.writer.onCall = {
            if (!cancelled) cancelled = setup.api.cancel(GenerationRunInput(1, 1)).data().cancelled
        }
        setup.api.start(cards(quantity = 40))
        setup.jobs.awaitIdle()
        assertEquals(true, cancelled)
        assertEquals("cancelled", setup.rows.runs.getValue(1).status)
        assertEquals("cancelled", setup.rows.jobs.getValue(1).state)
        assertTrue(setup.rows.drafts.size < 8)
    }

    @Test
    fun requestsThatCannotRunAreRefused() = runTest {
        val setup = setup(rows())
        val bad = GenerationRequest(1, "certo_errado", 61, "card", pageFrom = 3, pageTo = 2)
            .copy(instructions = "a".repeat(501))
        assertEquals(
            listOf("materialId", "subtype", "quantity", "instructions", "pageTo"),
            setup.api.estimate(bad).refusal().fields.orEmpty().map { it.field },
        )
        assertEquals(ErrorCode.MATERIAL_NOT_FOUND, setup.api.start(cards(material = 9)).refusal().code)
        assertEquals(ErrorCode.VALIDATION_ERROR, setup.api.start(cards(material = 2)).refusal().code)
        assertEquals(ErrorCode.VALIDATION_ERROR, setup.api.start(cards().copy(pageFrom = 2)).refusal().code)
        assertEquals(ErrorCode.TOPIC_NOT_FOUND, setup.api.start(cards(topic = 7)).refusal().code)
        assertEquals(ErrorCode.VALIDATION_ERROR, setup.api.start(cards().copy(variations = true)).refusal().code)
        assertEquals(ErrorCode.RUN_NOT_FOUND, setup.api.get(GenerationRunInput(1, 9)).refusal().code)
        assertEquals(ErrorCode.RUN_NOT_FOUND, setup.api.cancel(GenerationRunInput(1, 9)).refusal().code)
        setup.rows.topics[1] = "Vazio"
        assertEquals(ErrorCode.VALIDATION_ERROR, setup.api.start(cards(material = null, topic = 1)).refusal().code)
        assertEquals(0, setup.rows.runs.size)
    }

    @Test
    fun nothingIsGeneratedWithoutConsent() = runTest {
        val setup = setup(rows(), FakeBook(consent = false))
        assertEquals(ErrorCode.CONSENT_REQUIRED, setup.api.start(cards()).refusal().code)
    }

    @Test
    fun variationsStartFromTheApprovedItems() = runTest {
        val rows = rows().apply { approved = listOf("""{"front":" Uma   pergunta aprovada? "}""") }
        val setup = setup(rows)
        setup.api.start(cards(quantity = 1).copy(variations = true, instructions = "  curtas  "))
        setup.jobs.awaitIdle()
        val prompt = setup.writer.prompts.first()
        assertTrue("- Uma pergunta aprovada?" in prompt, prompt)
        assertTrue(prompt.endsWith("they never change the source and quote rules):\ncurtas"), prompt)
    }

    @Test
    fun batchesAreSpreadOverTheMaterial() {
        assertEquals(listOf(0, 2, 4), spreadIndices(5, 3))
        assertEquals(listOf(2), spreadIndices(5, 1))
        assertEquals(listOf(0, 1), spreadIndices(2, 3))
        assertEquals(2, pyRound(2.5))
        assertEquals(4, pyRound(3.5))
        assertEquals(3, pyRound(2.6))
        val big = listOf(chunk(1, 1, "concept", 1, 5000), chunk(2, 1, "concept", 1, 5000))
        assertEquals(
            listOf(listOf(1), listOf(2)),
            unitBatches(
                big.map {
                    SourceChunk(it)
                },
                "card",
            ).map { b -> b.map { it.id } },
        )
    }
}
