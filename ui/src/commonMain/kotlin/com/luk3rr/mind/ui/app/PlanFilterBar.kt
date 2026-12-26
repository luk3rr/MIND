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

private const val ANY_MASCULINE = "Todos"
private const val ANY_FEMININE = "Todas"

private fun dueName(due: DueFilter?): String = when (due) {
    null -> ANY_MASCULINE
    DueFilter.OVERDUE -> "Vencido"
    DueFilter.UPCOMING -> "A vencer"
    DueFilter.NONE -> "Sem prazo"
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
        CollectionChooser(plan, filter, ::choose)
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
            options.parents.firstOrNull { it.uid == filter.parentUid }?.let { cardName(it.id, it.title) }
                ?: ANY_FEMININE,
            listOf(Choice(ANY_FEMININE) { choose { copy(parentUid = null) } }) +
                options.parents.map { parent ->
                    Choice(cardName(parent.id, parent.title)) { choose { copy(parentUid = parent.uid) } }
                },
        )
        TextButton(
            { model.filter = PlanFilter() },
            Modifier.testTag("filter-clear"),
            enabled = filter != PlanFilter(),
        ) { Text("Limpar filtros") }
    }
}

/** The collections of the workspaces the subjects belong to; it is only there once there is a collection. */
@Composable
private fun CollectionChooser(plan: PlanView, filter: PlanFilter, choose: (PlanFilter.() -> PlanFilter) -> Unit) {
    if (plan.collections.isEmpty()) return
    Chooser(
        "filter-collection",
        "Coleção",
        plan.collections.firstOrNull { it.uid == filter.collectionUid }?.name ?: ANY_FEMININE,
        listOf(Choice(ANY_FEMININE) { choose { copy(collectionUid = null) } }) +
            plan.collections.map { collection ->
                Choice(collection.name) { choose { copy(collectionUid = collection.uid) } }
            },
    )
}
