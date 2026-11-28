/*
 * Filename: StudyApiImpl.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyNextOutput
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.StudyUndoOutput
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.core.contract.TodaySummary
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.FacetCounts
import com.luk3rr.mind.core.study.QueueBuilder
import com.luk3rr.mind.core.study.QueueRequest
import com.luk3rr.mind.core.study.QueuedCard
import com.luk3rr.mind.core.study.ReviewService
import com.luk3rr.mind.core.study.StudyService
import com.luk3rr.mind.core.study.StudySettingsRules
import kotlinx.serialization.json.JsonPrimitive

/** The study channels over the open workspaces. */
internal class StudyApiImpl(private val stores: OpenWorkspaces, private val clock: Clock, tz: TzOffset) : StudyApi {
    private val reviews = ReviewService(clock, tz)
    private val queues = QueueBuilder(tz)
    private val cards = StudyService(clock)

    override suspend fun today(input: StudyTodayInput): Result<TodayStudy> =
        stores.reading(input.workspaceId) { store ->
            val request = QueueRequest(clock(), filter = input.filter.toCardFilter())
            Result.Ok(
                TodayStudy(
                    counts = queues.counts(store, request),
                    settings = StudySettingsRules.read(store),
                    defaults = StudySettingsRules.defaults(),
                    facets = store.facets().toDto(),
                ),
            )
        }

    override suspend fun next(input: StudyNextInput): Result<StudyNextOutput> =
        stores.reading(input.workspaceId) { store ->
            val request =
                QueueRequest(
                    nowMs = clock(),
                    filter = input.filter.toCardFilter(),
                    extraNew = input.extraNew ?: 0,
                    early = input.early ?: false,
                    mix = input.mix,
                )
            val chosen = input.itemId?.let { QueuedCard(it, null) } ?: queues.queue(store, request).firstOrNull()
            val counts = queues.counts(store, request)
            if (chosen == null) {
                Result.Ok(StudyNextOutput(null, counts, queues.waiting(store, request), null))
            } else {
                when (val view = cards.cardView(store, chosen.itemId)) {
                    is Result.Fail -> view
                    is Result.Ok -> Result.Ok(StudyNextOutput(view.data, counts, null, chosen.mixKey))
                }
            }
        }

    override suspend fun rate(input: StudyRateInput): Result<EmptyOutput> =
        stores.writing(input.workspaceId) { reviews.rate(it, input) }

    override suspend fun undo(input: WorkspaceOnlyInput): Result<StudyUndoOutput> =
        stores.writing(input.workspaceId) { reviews.undo(it) }

    override suspend fun saveSettings(input: StudySaveSettingsInput): Result<StudySettingsInfo> =
        stores.writing(input.workspaceId) { StudySettingsRules.save(it, input) }

    override suspend fun summary(input: WorkspaceOnlyInput): Result<TodaySummary> =
        stores.reading(input.workspaceId) { store ->
            val counts = store.libraryCounts(Iso.format(clock()))
            Result.Ok(TodaySummary(counts.materials, counts.cards, counts.questions, counts.pendingFeedback))
        }
}

private fun StudyFilter?.toCardFilter() = CardFilter(this?.topicId, this?.materialId, this?.subtype)

private fun FacetCounts.toDto() = StudyFacets(
    topics = topics.map { Facet(JsonPrimitive(it.id), it.label, it.count) },
    materials = materials.map { Facet(JsonPrimitive(it.id), it.label, it.count) },
    subtypes = subtypes.map { Facet(JsonPrimitive(it.label), it.label, it.count) },
    cards = cards,
    questions = questions,
)
