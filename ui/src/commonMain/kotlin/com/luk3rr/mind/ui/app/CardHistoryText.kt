/*
 * Filename: CardHistoryText.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.planning.ChangeOrigin
import com.luk3rr.mind.core.planning.EditedField
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.TaskEvent
import com.luk3rr.mind.core.planning.TaskEventKind
import kotlin.time.Instant

private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L
private const val SECONDS_PER_DAY = 86_400L

internal fun eventText(event: TaskEvent): String {
    val from = event.from?.lane.orEmpty()
    val to = event.to?.lane.orEmpty()
    return when (event.kind) {
        TaskEventKind.CREATED -> "Criado em $to"
        TaskEventKind.MOVED -> movedText(event, from, to)
        TaskEventKind.EDITED -> "Alterado: " + event.fields.sorted().joinToString { fieldName(it) }
        TaskEventKind.ARCHIVED -> "Arquivado"
        TaskEventKind.RESTORED -> "Restaurado em $to"
    }
}

private fun movedText(event: TaskEvent, from: String, to: String): String {
    val done = event.to?.state == LaneState.DONE && event.from?.state != LaneState.DONE
    val elsewhere = event.from?.subjectUid != event.to?.subjectUid
    val moved = when {
        elsewhere -> "Movido para outro assunto, de $from para $to"
        else -> "Movido de $from para $to"
    }
    return if (done) "$moved (concluído)" else moved
}

private fun fieldName(field: EditedField) = when (field) {
    EditedField.TITLE -> "título"
    EditedField.DESCRIPTION -> "descrição"
    EditedField.DUE -> "prazo"
    EditedField.PARENT -> "tarefa pai"
    EditedField.MARKERS -> "categorias"
    EditedField.TAGS -> "tags"
}

internal fun originText(event: TaskEvent) = when (event.origin) {
    ChangeOrigin.MANUAL -> "na tela"
    ChangeOrigin.MCP -> event.client?.let { "pela IA ($it)" } ?: "pela IA"
}

/** `03/12/2026 09:15`, on the clock of the device. */
internal fun dateTimeText(isoUtc: String, tzOffset: TzOffset): String {
    val instant = Instant.parse(isoUtc).toEpochMilliseconds()
    val day = StudyDay.of(instant, tzOffset, rolloverHour = 0).split('-').reversed().joinToString("/")
    return "$day ${clockOf(instant, tzOffset)}"
}

/** "menos de 1 min", "45 min", "3 h 05 min" or "2 d 4 h". */
internal fun spanText(seconds: Long): String = when {
    seconds < SECONDS_PER_MINUTE -> "menos de 1 min"
    seconds < SECONDS_PER_DAY -> formatDuration(seconds.toInt())
    else -> "${seconds / SECONDS_PER_DAY} d ${seconds % SECONDS_PER_DAY / SECONDS_PER_HOUR} h"
}
