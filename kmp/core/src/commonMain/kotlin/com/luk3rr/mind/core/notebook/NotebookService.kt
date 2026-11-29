/*
 * Filename: notebook/NotebookService.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.notebook

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.CardCreated
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ErrorCounts
import com.luk3rr.mind.core.contract.ErrorEntry
import com.luk3rr.mind.core.contract.ErrorsList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.practice.QuestionViews
import com.luk3rr.mind.core.store.ErrorCardRow
import com.luk3rr.mind.core.store.FailureTally
import com.luk3rr.mind.core.store.ItemDetail
import com.luk3rr.mind.core.store.NewErrorCard
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val ONLY_APPROVED = "Só questões aprovadas têm caderno de erros."
private const val NEVER_MISSED = "Só é possível virar card uma questão que você errou."

/** Turns mistakes into cards and lists everything the student got wrong (`ErrorNotebook` of the TypeScript core). */
internal class NotebookService(private val clock: Clock) {
    /** Error cards from questions plus cards rated "Errei" at least once, the latest error first. */
    private suspend fun entries(store: WorkspaceStore, topicId: Int?): List<ErrorEntry> {
        val failures = store.failures()
        return store.errorCards(topicId).map { entry(it, failures[it.id]) }.sortedWith { a, b ->
            when {
                a.lastErrorAt == b.lastErrorAt -> b.itemId - a.itemId
                a.lastErrorAt < b.lastErrorAt -> 1
                else -> -1
            }
        }
    }

    private fun entry(row: ErrorCardRow, seen: FailureTally?): ErrorEntry {
        val payload = parse(row.payloadJson)
        val images = payload["images"] as? JsonObject ?: JsonObject(emptyMap())
        return ErrorEntry(
            itemId = row.id,
            front = text(payload, "front"),
            imageCount = images.values.sumOf { (it as? JsonArray)?.size ?: 0 },
            topic = row.topic,
            sourceTitle = row.sourceTitle,
            sourcePage = row.sourcePage,
            fromQuestion = row.origin == ERROR_NOTE,
            pdfSource = row.pdfMaterialId?.let { material ->
                row.sourcePage?.let { pdfSource(material, it, row.quote) }
            },
            failures = seen?.count ?: 0,
            lastErrorAt = seen?.last ?: row.createdAt,
        )
    }

    /** The entries of a topic (or of all), the counts of all of them, and the topics. */
    suspend fun list(store: WorkspaceStore, topicId: Int?): ErrorsList {
        val shown = entries(store, topicId)
        val everything = if (topicId == null) shown else entries(store, null)
        val counts =
            ErrorCounts(
                total = everything.size,
                fromQuestions = everything.count { it.fromQuestion },
                failedCards = everything.count { it.failures > 0 },
            )
        val topics = store.topicList().map { TopicInfo(it.id, it.name, it.cards, it.questions) }
        return ErrorsList(shown, counts, topics)
    }

    /** The answer that settles the request before anything is made, or `null` when the card must be created. */
    private suspend fun settled(
        store: WritableWorkspaceStore,
        detail: ItemDetail?,
        questionId: Int,
    ): Result<CardCreated>? = when {
        detail == null || detail.kind != "question" ->
            fail(ErrorCode.ITEM_NOT_FOUND, "Não existe questão com id $questionId.")

        detail.status != "approved" -> fail(ErrorCode.VALIDATION_ERROR, ONLY_APPROVED)

        else ->
            store.cardFor(questionId)?.let { Result.Ok(CardCreated(it, created = false)) }
                ?: if (store.missedCount(questionId) == 0) fail(ErrorCode.VALIDATION_ERROR, NEVER_MISSED) else null
    }

    /** Creates (once) the approved card that revisits a question answered wrongly. */
    suspend fun createCard(store: WritableWorkspaceStore, questionId: Int): Result<CardCreated> {
        val detail = store.itemDetail(questionId)
        settled(store, detail, questionId)?.let { return it }
        checkNotNull(detail)
        val payload = parse(detail.payloadJson)
        val card = errorCardText(detail.subtype, payload, QuestionViews.info(detail).options)
        val images = errorCardImages(payload)
        val body = JsonObject(
            buildMap {
                put("front", JsonPrimitive(card.front))
                put("back", JsonPrimitive(card.back))
                images?.let { put("images", it) }
            },
        )
        val now = Iso.format(clock())
        val existingRun = store.notebookRun(detail.runMaterialId)
        val id =
            store.write {
                val run = existingRun ?: insertNotebookRun(detail.runMaterialId, now)
                insertErrorCard(
                    NewErrorCard(
                        runId = run,
                        subtype = card.subtype,
                        payloadJson = body.toString(),
                        topicId = detail.topicId,
                        chunkId = detail.chunkId,
                        sourceTitle = detail.sourceTitle,
                        sourcePage = detail.sourcePage,
                        quote = detail.quote,
                        originItemId = questionId,
                        createdAt = now,
                    ),
                )
            }
        return Result.Ok(CardCreated(id, created = true))
    }

    private fun pdfSource(material: Int, page: Int, quote: String) = JsonObject(
        mapOf("materialId" to JsonPrimitive(material), "page" to JsonPrimitive(page), "quote" to JsonPrimitive(quote)),
    )

    private fun parse(json: String): JsonObject = try {
        Json.parseToJsonElement(json).jsonObject
    } catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
        JsonObject(emptyMap())
    }

    private companion object {
        const val ERROR_NOTE = "error_note"
    }
}
