/*
 * Filename: CardHistoryDialog.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.CardHistory
import com.luk3rr.mind.core.planning.LaneTime
import com.luk3rr.mind.core.planning.TaskEvent
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private val WIDEST = 560.dp
private const val SHARE = 0.96f

/** What happened to a card and how long it stayed in each lane. */
@Composable
internal fun CardHistoryDialog(model: PlanningModel, taskUid: String, tzOffset: TzOffset) {
    // Read again when the planning changes, as when an AI client moves the card while this is open.
    val loaded by produceState<Result<CardHistory?>?>(null, taskUid, model.plan) { value = model.history(taskUid) }
    AlertDialog(
        onDismissRequest = model.boards::closeHistory,
        modifier = Modifier.widthIn(max = WIDEST).fillMaxWidth(SHARE).testTag("history-window"),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            val card = (loaded as? Result.Ok)?.data
            Column {
                Text("Histórico")
                card?.let { CardTitle(it.id, it.title, MaterialTheme.typography.bodyMedium) }
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("history"),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                when (val result = loaded) {
                    null -> Text("Carregando…")

                    is Result.Fail -> Text(result.error.message, color = MaterialTheme.colorScheme.error)

                    is Result.Ok -> result.data?.let { History(it, tzOffset) }
                        ?: Text("Esta tarefa não existe mais.")
                }
            }
        },
        confirmButton = {
            TextButton(model.boards::closeHistory, Modifier.testTag("history-close")) { Text("Fechar") }
        },
    )
}

@Composable
private fun History(card: CardHistory, tzOffset: TzOffset) {
    val muted = LocalPalette.current.muted
    if (!card.fromStart) {
        Text(
            "Sem registros anteriores a esta versão do MIND: o tempo por raia começa a contar no primeiro " +
                "movimento registrado.",
            Modifier.testTag("history-partial"),
            color = muted,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (card.createdAt.isNotEmpty()) Fact("Criado", dateTimeText(card.createdAt, tzOffset), "history-created")
        card.completedAt?.let { Fact("Concluído", dateTimeText(it, tzOffset), "history-completed") }
        card.leadSeconds?.let { Fact("Da criação à conclusão", spanText(it), "history-lead") }
    }
    if (card.times.isNotEmpty()) {
        Section("Tempo em cada raia")
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) { card.times.forEach { LaneRowTime(it) } }
    }
    if (card.events.isNotEmpty()) {
        Section("Linha do tempo")
        card.events.asReversed().forEach { Entry(it, tzOffset) }
    }
}

@Composable
private fun Section(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        HorizontalDivider()
        Text(title, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun Fact(label: String, value: String, tag: String) {
    Row(Modifier.fillMaxWidth().testTag(tag), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Text(label, Modifier.weight(1f), color = LocalPalette.current.muted)
        Text(value)
    }
}

@Composable
private fun LaneRowTime(time: LaneTime) {
    Row(
        Modifier.fillMaxWidth().testTag("history-lane-${time.laneUid}"),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Text(if (time.current) "${time.lane} (atual)" else time.lane, Modifier.weight(1f))
        Text(spanText(time.seconds))
    }
}

@Composable
private fun Entry(event: TaskEvent, tzOffset: TzOffset) {
    Column(Modifier.testTag("history-event-${event.uid}")) {
        Text(eventText(event))
        Text(
            "${dateTimeText(event.at, tzOffset)} · ${originText(event)}",
            color = LocalPalette.current.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
