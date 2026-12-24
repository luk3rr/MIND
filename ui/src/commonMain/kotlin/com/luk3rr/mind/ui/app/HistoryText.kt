/*
 * Filename: HistoryText.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.sync.Direction
import com.luk3rr.mind.core.sync.Effect
import com.luk3rr.mind.core.sync.HistoryEntry
import com.luk3rr.mind.core.sync.HistoryKind
import com.luk3rr.mind.core.sync.HistoryResult
import com.luk3rr.mind.core.sync.KindSummary

private const val DAY_MS = 86_400_000L

private fun calendarDay(epochMs: Long, tzOffset: TzOffset) = StudyDay.of(epochMs, tzOffset, rolloverHour = 0)

/** When an exchange happened: `hoje 10:42`, `ontem 21:10` or `03/12 09:15`. */
internal fun whenText(atMs: Long, nowMs: Long, tzOffset: TzOffset): String {
    val day = calendarDay(atMs, tzOffset)
    val label = when (day) {
        calendarDay(nowMs, tzOffset) -> "hoje"
        calendarDay(nowMs - DAY_MS, tzOffset) -> "ontem"
        else -> day.split('-').let { (_, month, date) -> "$date/$month" }
    }
    return "$label ${clockOf(atMs, tzOffset)}"
}

/** The time of a line of the history: `hoje 10:42`, or `hoje 10:42–10:48` when several exchanges were joined in it. */
internal fun whenText(entry: com.luk3rr.mind.core.sync.HistoryEntry, nowMs: Long, tzOffset: TzOffset): String {
    val from = entry.fromMs ?: return whenText(entry.atMs, nowMs, tzOffset)
    val start = whenText(from, nowMs, tzOffset)
    val sameDay = calendarDay(from, tzOffset) == calendarDay(entry.atMs, tzOffset)
    return start + "–" + if (sameDay) clockOf(entry.atMs, tzOffset) else whenText(entry.atMs, nowMs, tzOffset)
}

/** What one thing of each kind is called, and several of them. */
private val WORDS: Map<HistoryKind, Pair<String, String>> = mapOf(
    HistoryKind.MATERIAL to ("material" to "materiais"),
    HistoryKind.CARD to ("card" to "cards"),
    HistoryKind.QUESTION to ("questão" to "questões"),
    HistoryKind.TOPIC to ("tópico" to "tópicos"),
    HistoryKind.FOLDER to ("pasta" to "pastas"),
    HistoryKind.REVIEW to ("revisão" to "revisões"),
    HistoryKind.ANSWER to ("resposta" to "respostas"),
    HistoryKind.CHAT to ("conversa" to "conversas"),
    HistoryKind.STUDY_TIME to ("intervalo de estudo" to "intervalos de estudo"),
    HistoryKind.IMAGE to ("imagem" to "imagens"),
    HistoryKind.SETTING to ("ajuste" to "ajustes"),
    HistoryKind.SUBJECT to ("assunto" to "assuntos"),
    HistoryKind.LANE to ("raia" to "raias"),
    HistoryKind.TASK to ("tarefa" to "tarefas"),
    HistoryKind.CATEGORY to ("categoria" to "categorias"),
    HistoryKind.COLLECTION to ("coleção" to "coleções"),
    HistoryKind.DRAWING to ("anotação" to "anotações"),
    HistoryKind.OTHER to ("outro dado" to "outros dados"),
)

private fun words(kind: HistoryKind) = WORDS.getValue(kind)

internal fun countText(kind: KindSummary): String {
    val (one, many) = words(kind.kind)
    return "${kind.count} ${if (kind.count == 1) one else many}"
}

/** The title of a group of the detail: `Cards (3)`. */
internal fun groupTitle(kind: KindSummary): String =
    words(kind.kind).second.replaceFirstChar { it.uppercase() } + " (${kind.count})"

/** What a group says when it has no names to show. */
internal fun groupLine(kind: KindSummary): String = if (kind.kind == HistoryKind.REVIEW && kind.subjects > 0) {
    "${countText(kind)} de ${kind.subjects} ${if (kind.subjects == 1) "card" else "cards"}"
} else {
    countText(kind)
}

/** What an exchange carried, in one line. */
internal fun itemsText(entry: HistoryEntry): String {
    val counts = entry.items.kinds.joinToString { countText(it) }
    return when {
        entry.result == HistoryResult.FAILED -> "nada"

        // A workspace deleted here because the other device deleted it: the line says where its backup is.
        entry.reason != null -> entry.reason.orEmpty()

        entry.wholeCopy -> if (counts.isEmpty()) "cópia inteira" else "cópia inteira: $counts"

        counts.isEmpty() -> "nada aplicado"

        else -> counts
    }
}

internal fun directionText(direction: Direction) = when (direction) {
    Direction.RECEIVED -> "↓ Recebido"
    Direction.SENT -> "↑ Enviado"
}

internal fun effectText(effect: Effect?) = when (effect) {
    Effect.CREATED -> "criado"
    Effect.CHANGED -> "alterado"
    Effect.DELETED -> "apagado"
    null -> "enviado"
}

internal fun failureDetail(entry: HistoryEntry): String {
    val reason = entry.reason?.trimEnd('.') ?: "Sem motivo informado"
    return when (entry.direction) {
        Direction.RECEIVED -> "$reason. A próxima troca tenta de novo."
        Direction.SENT -> "O outro aparelho não aplicou o que recebeu: $reason. A próxima troca tenta de novo."
    }
}
