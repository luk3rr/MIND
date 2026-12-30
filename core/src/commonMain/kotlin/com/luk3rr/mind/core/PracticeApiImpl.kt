/*
 * Filename: PracticeApiImpl.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.Facet
import com.luk3rr.mind.core.contract.OpenFeedbackInput
import com.luk3rr.mind.core.contract.OpenFeedbackOutput
import com.luk3rr.mind.core.contract.PendingCount
import com.luk3rr.mind.core.contract.PracticeAnswerInput
import com.luk3rr.mind.core.contract.PracticeAnswerOutput
import com.luk3rr.mind.core.contract.PracticeCounts
import com.luk3rr.mind.core.contract.PracticeCountsInput
import com.luk3rr.mind.core.contract.PracticeNextInput
import com.luk3rr.mind.core.contract.PracticeNextOutput
import com.luk3rr.mind.core.contract.PracticeSaveSettingsInput
import com.luk3rr.mind.core.contract.PracticeSettingsInfo
import com.luk3rr.mind.core.contract.PracticeSettingsPair
import com.luk3rr.mind.core.contract.ReleaseBlockInput
import com.luk3rr.mind.core.contract.ReleaseBlockOutput
import com.luk3rr.mind.core.contract.ReleasedCount
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.listing.sortedByName
import com.luk3rr.mind.core.practice.PracticeService
import com.luk3rr.mind.core.practice.PracticeSettingsRules
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.FacetCounts
import kotlinx.serialization.json.JsonPrimitive

/** The practice channels over the open workspaces. */
internal class PracticeApiImpl(private val stores: OpenWorkspaces, clock: Clock, tz: TzOffset) : PracticeApi {
    private val practice = PracticeService(clock, tz)

    override suspend fun next(input: PracticeNextInput): Result<PracticeNextOutput> =
        stores.reading(input.workspaceId) {
            practice.next(it, input.filter.toFilter(), input.redo ?: false, input.exclude.orEmpty().toSet(), input.mix)
        }

    override suspend fun answer(input: PracticeAnswerInput): Result<PracticeAnswerOutput> =
        stores.writing(input.workspaceId) { practice.answer(it, input) }

    override suspend fun counts(input: PracticeCountsInput): Result<PracticeCounts> =
        stores.reading(input.workspaceId) { Result.Ok(practice.counts(it, input.filter.toFilter())) }

    override suspend fun facets(input: WorkspaceOnlyInput): Result<StudyFacets> =
        stores.reading(input.workspaceId) { Result.Ok(it.questionFacets().toDto()) }

    override suspend fun settings(input: WorkspaceOnlyInput): Result<PracticeSettingsPair> =
        stores.reading(input.workspaceId) { PracticeSettingsRules.pair(it) }

    override suspend fun saveSettings(input: PracticeSaveSettingsInput): Result<PracticeSettingsInfo> =
        stores.writing(input.workspaceId) { PracticeSettingsRules.save(it, input) }

    override suspend fun pendingCount(input: WorkspaceOnlyInput): Result<PendingCount> =
        stores.reading(input.workspaceId) { Result.Ok(PendingCount(practice.pendingCount(it))) }

    override suspend fun openFeedback(input: OpenFeedbackInput): Result<OpenFeedbackOutput> =
        stores.writing(input.workspaceId) { practice.openFeedback(it, input.limit) }

    override suspend fun releaseBlock(input: ReleaseBlockInput): Result<ReleaseBlockOutput> =
        stores.writing(input.workspaceId) { store ->
            when (val released = practice.releaseBlock(store, input.attemptIds)) {
                is Result.Fail -> released
                is Result.Ok -> Result.Ok(ReleaseBlockOutput(released.data))
            }
        }

    override suspend fun releaseAbandoned(input: WorkspaceOnlyInput): Result<ReleasedCount> =
        stores.writing(input.workspaceId) { Result.Ok(ReleasedCount(practice.releaseAbandoned(it))) }
}

private fun StudyFilter?.toFilter() = CardFilter(this?.topicId, this?.materialId, this?.subtype)

internal fun FacetCounts.toDto() = StudyFacets(
    topics = topics.sortedByName { it.label }.map { Facet(JsonPrimitive(it.id), it.label, it.count) },
    materials = materials.sortedByName { it.label }.map { Facet(JsonPrimitive(it.id), it.label, it.count) },
    subtypes = subtypes.map { Facet(JsonPrimitive(it.label), it.label, it.count) },
    cards = cards,
    questions = questions,
)
