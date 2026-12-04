/*
 * Filename: RunNotes.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.contract.RunView
import kotlin.math.roundToLong

private const val FINE_UNITS = 10_000L
private const val FINE_DIGITS = 4

/** "US$ 0,0123": the small amounts of a generation, with four decimals. */
internal fun fineDollars(value: Double): String {
    val units = (value * FINE_UNITS).roundToLong()
    return "US$ ${units / FINE_UNITS},${(units % FINE_UNITS).toString().padStart(FINE_DIGITS, '0')}"
}

private fun counted(count: Int, one: String, many: String) =
    if (count == 0) null else "$count ${if (count == 1) one else many}"

/** Why a run made fewer items than asked, in one line; `null` when there is nothing to explain. */
internal fun shortfallText(run: RunView): String? {
    val discarded = run.discardedNoSource + run.discardedInvalid + run.discardedDuplicate +
        run.discardedUnsupported + run.discardedOutOfScope
    // What neither became an item nor was discarded: the model simply returned fewer.
    val missing = (run.requested - run.generated - discarded).coerceAtLeast(0)
    val parts = listOfNotNull(
        counted(run.discardedNoSource, "sem fonte verificável", "sem fonte verificável"),
        counted(run.discardedInvalid, "inválido (formato ou conta)", "inválidos (formato ou conta)"),
        counted(run.discardedDuplicate, "repetido", "repetidos"),
        counted(run.discardedUnsupported, "reprovado pela revisão", "reprovados pela revisão"),
        counted(run.discardedOutOfScope, "fora do escopo da disciplina", "fora do escopo da disciplina"),
        "uma segunda rodada em trechos ainda não usados".takeIf { run.rounds > 1 },
        "o material não tinha conteúdo da disciplina para $missing ${if (missing == 1) "item" else "itens"}"
            .takeIf { missing > 0 && run.status == "done" },
    )
    return parts.joinToString(" · ").ifEmpty { null }
}

private val REASONS = mapOf(
    "wrong_subtype" to "tipo diferente do pedido",
    "empty_front" to "frente vazia",
    "not_self_contained" to "depende do trecho de origem (não se entende sozinho)",
    "empty_back" to "verso vazio",
    "cloze_without_gap" to "lacuna ausente no cloze",
    "true_false_without_verdict" to "verso sem Verdadeiro/Falso",
    "empty_statement" to "enunciado vazio",
    "empty_explanation" to "comentário vazio",
    "bad_answer" to "gabarito inválido",
    "wrong_option_count" to "quantidade de alternativas errada",
    "bad_option_keys" to "letras das alternativas fora de ordem",
    "empty_option" to "alternativa sem texto ou sem justificativa",
    "duplicate_options" to "alternativas repetidas",
    "unknown_profile" to "perfil desconhecido",
    "calc_missing" to "sem a conta da questão",
    "calc_expression" to "conta que o app não consegue calcular",
    "calc_missing_value" to "alternativa sem valor numérico",
    "calc_duplicate_values" to "duas alternativas com o mesmo valor",
    "calc_mismatch" to "o gabarito não confere com a conta",
    "calc_text_mismatch" to "o texto da resposta mostra outro número",
    "calc_ambiguous" to "uma alternativa errada mostra o valor certo",
    "chunk_not_in_batch" to "trecho citado não existe no pedido",
    "source_is_context" to "citação tirada de um trecho que serve só de contexto",
    "quote_too_short" to "citação curta demais",
    "quote_not_in_chunk" to "citação não encontrada no trecho",
    "invalid_source" to "fonte inválida",
    "duplicate" to "já existe um item igual",
    "no_verdict" to "o revisor não opinou",
)

private val REVIEWERS = mapOf(
    "unsupported:" to "reprovado pela revisão",
    "out_of_scope:" to "fora do escopo da disciplina",
)

/** The reason of one discarded item in words; the reviewer's own words follow the verdict. */
internal fun reasonText(reason: String): String {
    val verdict = REVIEWERS.entries.firstOrNull { reason.startsWith(it.key) }
        ?: return REASONS[reason] ?: reason
    val why = reason.removePrefix(verdict.key).trim()
    return if (why.isEmpty()) verdict.value else "${verdict.value}: $why"
}
