/*
 * Filename: DiscardFromStudyTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewItemInput
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyRateInput
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private const val GOOD = 3

/** What "Descartar" does to a card that is being studied, over a copy of the frozen workspace. */
class DiscardFromStudyTest {
    @Test
    fun aDiscardedCardLeavesTheQueueKeepsItsHistoryAndComesBackAsItWas() = runBlocking {
        val replay = ScenarioReplay(copyFixtureDataDir("study", "study"), "study")
        replay.start()
        replay.nowMs = Instant.parse("2026-03-10T12:00:00Z").toEpochMilli()
        val study = replay.core.study
        val review = replay.core.review

        suspend fun next() = checkNotNull((study.next(StudyNextInput(1)) as Result.Ok).data.card).itemId

        val card = next()
        check(study.rate(StudyRateInput(1, card, GOOD)) is Result.Ok)
        val shape = buildJsonObject {
            put("itemIds", JsonArray(listOf(JsonPrimitive(card))))
            put("cardState", JsonArray(emptyList()))
            put("reviewLog", JsonArray(emptyList()))
            put("reviewLogCount", JsonPrimitive(0))
        }
        val history = replay.rows(shape)
        val item = ReviewItemInput(1, card)

        check(review.discardApproved(item) is Result.Ok)

        assertEquals("discarded", (review.get(item) as Result.Ok).data.item.status)
        assertNotEquals(card, next(), "a discarded card is not studied")
        assertEquals(history, replay.rows(shape), "the schedule and the history are kept")

        check(review.restore(item) is Result.Ok)

        assertEquals("approved", (review.get(item) as Result.Ok).data.item.status)
        assertEquals(history, replay.rows(shape))
        replay.close()
    }
}
