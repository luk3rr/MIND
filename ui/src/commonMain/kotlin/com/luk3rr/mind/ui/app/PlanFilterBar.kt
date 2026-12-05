/*
 * Filename: PlanFilterBar.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.planning.DueFilter
import com.luk3rr.mind.core.planning.PlanFilter
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.filterOptions
import com.luk3rr.mind.core.planning.within
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space

private const val ANY_MASCULINE = "todos"
private const val ANY_FEMININE = "todas"

private fun dueName(due: DueFilter?): String = when (due) {
    null -> ANY_MASCULINE
    DueFilter.OVERDUE -> "vencido"
    DueFilter.UPCOMING -> "a vencer"
    DueFilter.NONE -> "sem prazo"
}

/** The filters of the tasks, which combine; they stay while the person goes between the screens of the planning. */
@Composable
internal fun PlanFilterBar(model: PlanningModel, plan: PlanView) {
    val filter = model.filter.within(plan)
    val options = plan.filterOptions()
    fun choose(change: PlanFilter.() -> PlanFilter) {
        model.filter = filter.change()
    }
    FlowRow(
        Modifier.fillMaxWidth().testTag("plan-filters"),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Chooser(
            "filter-subject",
            "Assunto",
            filter.subjectUid?.let { plan.subject(it)?.title } ?: ANY_MASCULINE,
            listOf(Choice(ANY_MASCULINE) { choose { copy(subjectUid = null) } }) +
                plan.subjects.map { subject -> Choice(subject.title) { choose { copy(subjectUid = subject.uid) } } },
        )
        Chooser(
            "filter-lane",
            "Raia",
            filter.lane ?: ANY_FEMININE,
            listOf(Choice(ANY_FEMININE) { choose { copy(lane = null) } }) +
                options.lanes.map { lane -> Choice(lane) { choose { copy(lane = lane) } } },
        )
        Chooser(
            "filter-tag",
            "Tag",
            filter.tag?.let { "#$it" } ?: ANY_FEMININE,
            listOf(Choice(ANY_FEMININE) { choose { copy(tag = null) } }) +
                options.tags.map { tag -> Choice("#$tag") { choose { copy(tag = tag) } } },
        )
        Chooser(
            "filter-due",
            "Prazo",
            dueName(filter.due),
            (listOf(null) + DueFilter.entries).map { due -> Choice(dueName(due)) { choose { copy(due = due) } } },
        )
        Chooser(
            "filter-parent",
            "Tarefa pai",
            options.parents.firstOrNull { it.uid == filter.parentUid }?.title ?: ANY_FEMININE,
            listOf(Choice(ANY_FEMININE) { choose { copy(parentUid = null) } }) +
                options.parents.map { parent -> Choice(parent.title) { choose { copy(parentUid = parent.uid) } } },
        )
        LabeledCheck("Só com revisão pendente", filter.reviewOnly, "filter-review") {
            choose { copy(reviewOnly = it) }
        }
        TextButton(
            { model.filter = PlanFilter() },
            Modifier.testTag("filter-clear"),
            enabled = filter != PlanFilter(),
        ) { Text("Limpar filtros") }
    }
}
