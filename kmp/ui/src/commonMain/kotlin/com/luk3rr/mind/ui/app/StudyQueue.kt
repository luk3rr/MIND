/*
 * Filename: StudyQueue.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.MixRequest
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyFacets
import com.luk3rr.mind.core.contract.StudyFilter
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput

/** How many extra new cards "study more" lets in. */
const val MORE_NEW: Int = 10

/** What the Study screen asks the queue for: the filter, the mix and what goes beyond the queue of the day. */
class StudyQueue(private val core: CoreApi, private val workspaceId: Int, private val filters: FilterStore) {
    var filter: StudyFilter by mutableStateOf(filters.load())
        private set
    var mix: MixChoice by mutableStateOf(MixChoice.SETTING)
        private set

    /** The topics, materials and types of the workspace with how many cards each holds. */
    var facets: StudyFacets? by mutableStateOf(null)
        private set
    private var interleave = false
    private var extraNew = 0
    private var early = false

    /** The group of the card shown, so the rotation of a mixed queue continues from it. */
    private var mixKey: String? = null

    /** Reads the choices again; true when the filter pointed at something that no longer has cards. */
    suspend fun load(): Boolean {
        val settings = core.practice.settings(WorkspaceOnlyInput(workspaceId))
        interleave = (settings as? Result.Ok)?.data?.settings?.interleave == true
        val today = core.study.today(StudyTodayInput(workspaceId))
        facets = (today as? Result.Ok)?.data?.facets
        val kept = facets?.let { filter.within(it) } ?: filter
        val changed = kept != filter
        if (changed) choose(kept)
        return changed
    }

    fun choose(next: StudyFilter) {
        filter = next
        filters.save(next)
        mixKey = null
    }

    fun choose(next: MixChoice) {
        mix = next
        mixKey = null
    }

    /** Lets in more new cards than the daily limit allows. */
    fun moreNew() {
        extraNew += MORE_NEW
    }

    /** Brings forward the cards that are due later today. */
    fun studyEarly() {
        early = true
    }

    fun shown(key: String?) {
        mixKey = key
    }

    /** The request for the next card; with [keep], for that card again. */
    fun input(keep: Int? = null) = StudyNextInput(
        workspaceId,
        filter = filter.takeIf { it != StudyFilter() },
        extraNew = extraNew.takeIf { it > 0 },
        early = true.takeIf { early },
        mix = mixOf(mix, filter, interleave)?.let { MixRequest(it, mixKey) },
        itemId = keep,
    )
}
