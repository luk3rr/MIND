/*
 * Filename: generation/Calculation.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import kotlin.math.abs
import kotlin.math.pow

private val NUMBER = Regex("(-|−)?[\\s\\u00A0\\u202F]?([0-9][0-9.,]*[0-9]|[0-9])")
private const val GROUP = 3
private const val HALF = 0.5
private const val RELATIVE_SLACK = 1e-9
private const val ABSOLUTE_SLACK = 1e-12

/** `1.234` or `12.345.678`: groups of three digits separated by dots. */
private fun isThousands(raw: String): Boolean {
    val groups = raw.split('.')
    val rest = groups.drop(1)
    return rest.isNotEmpty() && groups.first().length in 1..GROUP &&
        groups.all { group -> group.isNotEmpty() && group.all { it in '0'..'9' } } && rest.all { it.length == GROUP }
}

private fun plainNumber(raw: String): String {
    val dot = raw.lastIndexOf('.')
    val comma = raw.lastIndexOf(',')
    return when {
        dot >= 0 && comma > dot -> raw.replace(".", "").replaceFirst(",", ".")
        dot >= 0 && comma >= 0 -> raw.replace(",", "")
        comma >= 0 -> raw.replaceFirst(",", ".")
        isThousands(raw) -> raw.replace(".", "")
        else -> raw
    }
}

/** The numbers written in a text, reading Brazilian (`1.234,56`) and plain (`1234.56`) formats. */
internal fun numbersIn(text: String): List<Double> = NUMBER.findAll(text).mapNotNull { match ->
    val value = plainNumber(match.groupValues[2]).toDoubleOrNull()?.takeIf { it.isFinite() }
    value?.let { if (match.groupValues[1].isEmpty()) it else -it }
}.toList()

/** The result of redoing the arithmetic of a calculation question. */
internal class CalcCheck(val problem: String?, val computed: Double? = null)

private class Checked(val computed: Double, val tolerance: Double) {
    fun shows(text: String) = numbersIn(text).any { abs(it - computed) <= tolerance }
}

private fun valueProblem(values: List<Double>, options: List<OptionOut>, answer: String, check: Checked): String? {
    val repeated = values.indices.any { first ->
        (first + 1 until values.size).any { abs(values[first] - values[it]) <= check.tolerance }
    }
    val matching = options.filterIndexed { index, _ -> abs(values[index] - check.computed) <= check.tolerance }
    return when {
        repeated -> "calc_duplicate_values"

        matching.size != 1 || matching.first().key != answer -> "calc_mismatch"

        !check.shows(matching.first().text) -> "calc_text_mismatch"

        // A wrong option must not show the right number either, whatever its `value` says.
        options.any { it.key != answer && check.shows(it.text) } -> "calc_ambiguous"

        else -> null
    }
}

/**
 * Checks a calculation question by doing the arithmetic: the expression must evaluate, the answer option must hold that
 * value (at the stated decimals) in both `value` and its text, and no other option may hold it.
 */
internal fun checkCalculation(calculation: CalculationOut?, options: List<OptionOut>, answer: String): CalcCheck {
    if (calculation == null) return CalcCheck("calc_missing")
    val computed = evaluate(calculation.expression) ?: return CalcCheck("calc_expression")
    val values = options.mapNotNull { option -> option.value?.takeIf { it.isFinite() } }
    if (values.size != options.size) return CalcCheck("calc_missing_value", computed)
    val tolerance = HALF * 10.0.pow(-calculation.decimals) * (1 + RELATIVE_SLACK) + ABSOLUTE_SLACK
    return CalcCheck(valueProblem(values, options, answer, Checked(computed, tolerance)), computed)
}
