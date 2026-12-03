/*
 * Filename: StudyService.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Previews
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.FsrsScheduler
import com.luk3rr.mind.core.reader.pdfSourceJson
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.WorkspaceStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What a rating would do to a card; nothing is saved (the app reads the data, it does not write it yet). */
data class ReviewOutcome(val due: String, val state: Int, val reps: Int, val lapses: Int)

/** The card of one item with the preview of each rating, computed by the FSRS port. */
internal class StudyService(private val nowMs: () -> Long) {
    suspend fun cardView(store: WorkspaceStore, itemId: Int): Result<CardView> {
        val row = store.item(itemId) ?: return notFound(itemId)
        val state = store.cardState(itemId)?.toSchedule()
        val now = nowMs()
        val previews = scheduler(store).preview(state, now)
        val payload = payloadOf(row)
        val question = row.kind == "question"
        val source = store.itemDetail(itemId)
        val (front, back) =
            cardSides(
                row.subtype,
                text(payload, if (question) "statement" else "front"),
                text(payload, if (question) "explanation" else "back"),
            )
        return Result.Ok(
            CardView(
                itemId = row.id,
                subtype = row.subtype,
                topic = row.topic,
                sourceTitle = row.sourceTitle,
                sourcePage = row.sourcePage,
                pdfSource = source?.let { pdfSourceJson(it.pdfMaterialId, it.sourcePage, it.quote) },
                isNew = state == null,
                front = front,
                back = back,
                images = payload["images"] as? JsonObject ?: JsonObject(emptyMap()),
                previews =
                Previews(
                    again = formatInterval(previews.getValue(Rating.AGAIN)),
                    hard = formatInterval(previews.getValue(Rating.HARD)),
                    good = formatInterval(previews.getValue(Rating.GOOD)),
                    easy = formatInterval(previews.getValue(Rating.EASY)),
                ),
            ),
        )
    }

    suspend fun previewReview(store: WorkspaceStore, itemId: Int, rating: Rating): Result<ReviewOutcome> {
        if (store.item(itemId) == null) return notFound(itemId)
        val state = store.cardState(itemId)?.toSchedule()
        val after = scheduler(store).review(state, rating, nowMs())
        return Result.Ok(ReviewOutcome(after.due, after.state, after.reps, after.lapses))
    }

    private suspend fun scheduler(store: WorkspaceStore) = FsrsScheduler(parametersFrom(store.meta()))

    private fun notFound(itemId: Int) = fail(ErrorCode.ITEM_NOT_FOUND, "Não existe item com id $itemId.")

    private fun payloadOf(row: ItemRow): JsonObject = try {
        Json.parseToJsonElement(row.payloadJson).jsonObject
    } catch (@Suppress("SwallowedException") error: IllegalArgumentException) {
        JsonObject(emptyMap())
    }

    private fun text(payload: JsonObject, key: String): String =
        payload[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() ?: it.toString() } ?: ""
}

/** The schedule a stored card state holds. */
internal fun CardScheduleRow.toSchedule() = CardSchedule(fsrsJson, due, state, reps, lapses)
