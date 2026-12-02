/*
 * Filename: generation/Expression.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.text.trimJs
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

private const val MAX_EXPRESSION = 300
private const val MAX_DEPTH = 40

private val FUNCTIONS: Map<String, (Double) -> Double> = mapOf(
    "sqrt" to { value -> sqrt(value) },
    "ln" to { value -> ln(value) },
    "log10" to { value -> log10(value) },
    "exp" to { value -> exp(value) },
    "abs" to { value -> abs(value) },
)
private val CONSTANTS = mapOf("pi" to PI, "e" to E)
private val TOKEN = Regex("([0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?)|([a-z][a-z0-9]*)|[^ \\t\\n]")

private class BadExpression : Exception()

/** A recursive descent parser that computes as it reads; nothing of the text is ever run as code. */
private class Calculator(private val pieces: List<String>) {
    private var position = 0
    private var depth = 0

    fun value(): Double {
        val result = sum()
        if (position != pieces.size) throw BadExpression()
        return result
    }

    private fun peek() = pieces.getOrNull(position)

    private fun take() = pieces.getOrNull(position++) ?: throw BadExpression()

    private fun nested(): Double {
        if (++depth > MAX_DEPTH) throw BadExpression()
        val inner = sum()
        if (take() != ")") throw BadExpression()
        depth -= 1
        return inner
    }

    private fun primary(): Double {
        val symbol = take()
        val function = FUNCTIONS[symbol]
        return when {
            symbol.first() in '0'..'9' -> symbol.toDouble()

            symbol == "(" -> nested()

            function != null -> {
                if (take() != "(") throw BadExpression()
                function(nested())
            }

            else -> CONSTANTS[symbol] ?: throw BadExpression()
        }
    }

    private fun unary(): Double = when (peek()) {
        "-" -> {
            take()
            -unary()
        }

        "+" -> {
            take()
            unary()
        }

        else -> power()
    }

    private fun power(): Double {
        val base = primary()
        if (peek() != "^") return base
        take()
        return base.pow(unary())
    }

    private fun product(): Double {
        var value = unary()
        while (peek() == "*" || peek() == "/") {
            value = if (take() == "*") value * unary() else value / unary()
        }
        return value
    }

    private fun sum(): Double {
        var value = product()
        while (peek() == "+" || peek() == "-") {
            value = if (take() == "+") value + product() else value - product()
        }
        return value
    }
}

/**
 * Evaluates an arithmetic expression: numbers with a decimal point, `+ - * / ^`, parentheses, `sqrt ln log10 exp abs`
 * and the constants `pi` and `e`. `null` for anything else, for a malformed expression and for a result that is not a
 * finite number.
 */
internal fun evaluate(expression: String): Double? {
    val text = trimJs(
        expression.replace('×', '*').replace('·', '*').replace('÷', '/').replace('−', '-').replace('–', '-'),
    )
    if (text.isEmpty() || text.length > MAX_EXPRESSION) return null
    return try {
        Calculator(TOKEN.findAll(text).map { it.value }.toList()).value().takeIf { it.isFinite() }
    } catch (_: BadExpression) {
        null
    }
}
