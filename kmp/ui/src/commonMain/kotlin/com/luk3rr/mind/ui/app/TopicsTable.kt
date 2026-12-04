/*
 * Filename: TopicsTable.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicStat
import com.luk3rr.mind.core.listing.WITHOUT_TOPIC
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.textColumn

private val NAME_WIDTH = 130.dp
private val COUNT_WIDTH = 68.dp
private val ACTIONS_WIDTH = 190.dp

/** A line of the table of topics: a topic with how its answers went, or, with no [topic], the items without one. */
internal class TopicRow(val topic: TopicInfo?, val figure: TopicStat?) {
    val cards get() = topic?.cards ?: figure?.cards ?: 0
    val questions get() = topic?.questions ?: figure?.questions ?: 0
    val answers get() = figure?.events ?: 0
}

/** What can be done from the row of a topic. */
internal class TopicHandlers(
    val canWrite: Boolean,
    val canMerge: Boolean,
    val train: (TopicInfo) -> Unit,
    val seeItems: (Int) -> Unit,
    val ask: (TopicAction) -> Unit,
)

@Composable
internal fun TopicsTable(rows: List<TopicRow>, handlers: TopicHandlers) {
    val columns = listOf(
        textColumn<TopicRow>("Tópico", NAME_WIDTH, grow = 1f, primary = true) { it.topic?.name ?: "Sem tópico" },
        textColumn("Cards", COUNT_WIDTH, numeric = true) { it.cards.toString() },
        textColumn("Questões", COUNT_WIDTH, numeric = true) { it.questions.toString() },
        textColumn("Respostas", COUNT_WIDTH, numeric = true) { it.answers.toString() },
        TableColumn("Acerto", ACCURACY_WIDTH, numeric = true, primary = true) { row ->
            Accuracy(
                row.figure?.accuracy?.takeIf { row.answers > 0 },
                row.answers > 0 && row.figure?.smallSample == true,
            )
        },
        TableColumn("", ACTIONS_WIDTH, grow = 1f, primary = true) { Actions(it.topic, handlers) },
    )
    DataTable(columns, rows, { it.topic?.id ?: WITHOUT_TOPIC }, rowTag = { "topic-${it.topic?.id ?: "none"}" })
}

@Composable
private fun Actions(topic: TopicInfo?, handlers: TopicHandlers) {
    FlowRow {
        if (topic == null) {
            Action("Ver itens", "items-without-topic", true) { handlers.seeItems(WITHOUT_TOPIC) }
        } else {
            val write = handlers.canWrite
            Action("Ver itens", "items-of-${topic.id}", true) { handlers.seeItems(topic.id) }
            Action("Treinar", "train-${topic.id}", write) { handlers.train(topic) }
            ActionMenu(
                listOf(
                    MenuAction("Renomear", "rename-${topic.id}", write) { handlers.ask(TopicAction.Rename(topic)) },
                    MenuAction("Mesclar", "merge-${topic.id}", write && handlers.canMerge) {
                        handlers.ask(TopicAction.Merge(topic))
                    },
                    MenuAction("Excluir", "delete-${topic.id}", write, destructive = true) {
                        handlers.ask(TopicAction.Delete(topic))
                    },
                ),
                "more-topic-${topic.id}",
            )
        }
    }
}

@Composable
private fun Action(label: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick, Modifier.testTag(tag), enabled) { Text(label) }
}
