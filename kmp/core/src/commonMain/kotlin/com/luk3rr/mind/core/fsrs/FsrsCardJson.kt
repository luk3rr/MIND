/*
 * Filename: FsrsCardJson.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.fsrs

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.floor

/** Reads and writes the `fsrs_json` of `card_state`, the card of `ts-fsrs` with ISO-8601 dates. */
object FsrsCardJson {
    private const val MAX_PLAIN = 1e15

    fun parse(json: String): FsrsCard {
        val obj = Json.parseToJsonElement(json).jsonObject
        fun field(key: String) = obj.getValue(key).jsonPrimitive
        return FsrsCard(
            dueMs = Iso.parse(field("due").content),
            stability = field("stability").double,
            difficulty = field("difficulty").double,
            scheduledDays = field("scheduled_days").int,
            reps = field("reps").int,
            lapses = field("lapses").int,
            learningSteps = obj["learning_steps"]?.jsonPrimitive?.int ?: 0,
            state = field("state").int,
            lastReviewMs = obj["last_review"]?.jsonPrimitive?.contentOrNull?.let(Iso::parse),
        )
    }

    /** The text `JSON.stringify` writes for the stored card: fixed key order, dates with milliseconds. */
    fun serialize(card: FsrsCard): String = buildString {
        append("{\"due\":\"").append(Iso.format(card.dueMs)).append("\",")
        append("\"stability\":").append(number(card.stability)).append(',')
        append("\"difficulty\":").append(number(card.difficulty)).append(',')
        append("\"scheduled_days\":").append(card.scheduledDays).append(',')
        append("\"reps\":").append(card.reps).append(',')
        append("\"lapses\":").append(card.lapses).append(',')
        append("\"learning_steps\":").append(card.learningSteps).append(',')
        append("\"state\":").append(card.state).append(',')
        append("\"last_review\":")
        append(card.lastReviewMs?.let { "\"${Iso.format(it)}\"" } ?: "null")
        append('}')
    }

    /** Numbers as JavaScript prints them: whole values without a fraction. */
    private fun number(value: Double): String =
        if (value == floor(value) && abs(value) < MAX_PLAIN) value.toLong().toString() else value.toString()
}

/** UTC timestamps in the form `toISOString()` writes: `2026-01-10T09:10:00.000Z`. */
internal object Iso {
    private const val DAY_MS = 86_400_000L
    private const val HOUR_MS = 3_600_000L
    private const val MINUTE_MS = 60_000L
    private const val SECOND_MS = 1_000L
    private const val DAYS_FROM_0000_TO_1970 = 719_468L
    private const val DAYS_PER_400_YEARS = 146_097L
    private const val YEAR_DIGITS = 4
    private const val MILLI_DIGITS = 3
    private val PATTERN = Regex("""(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})(?:\.(\d{1,3}))?Z""")

    private fun Long.digits(count: Int): String = toString().padStart(count, '0')

    fun format(ms: Long): String {
        val inDay = ms.mod(DAY_MS)
        val (year, month, day) = civil(ms.floorDiv(DAY_MS))
        return year.digits(YEAR_DIGITS) + "-" + month.digits(2) + "-" + day.digits(2) +
            "T" + (inDay / HOUR_MS).digits(2) + ":" + (inDay % HOUR_MS / MINUTE_MS).digits(2) +
            ":" + (inDay % MINUTE_MS / SECOND_MS).digits(2) + "." + (inDay % SECOND_MS).digits(MILLI_DIGITS) + "Z"
    }

    fun parse(text: String): Long {
        val match = requireNotNull(PATTERN.matchEntire(text)) { "Invalid date: $text" }
        val parts = match.groupValues
        val milli = parts[7].padEnd(MILLI_DIGITS, '0').toLong()
        return daysFromCivil(parts[1].toLong(), parts[2].toLong(), parts[3].toLong()) * DAY_MS +
            parts[4].toLong() * HOUR_MS + parts[5].toLong() * MINUTE_MS + parts[6].toLong() * SECOND_MS + milli
    }

    /** Days since 1970-01-01 to a calendar date (Howard Hinnant's algorithm). */
    private fun civil(daysSinceEpoch: Long): Triple<Long, Long, Long> {
        val z = daysSinceEpoch + DAYS_FROM_0000_TO_1970
        val era = z.floorDiv(DAYS_PER_400_YEARS)
        val dayOfEra = z - era * DAYS_PER_400_YEARS
        val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36524 - dayOfEra / 146096) / 365
        val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
        val monthPrime = (5 * dayOfYear + 2) / 153
        val day = dayOfYear - (153 * monthPrime + 2) / 5 + 1
        val month = if (monthPrime < 10) monthPrime + 3 else monthPrime - 9
        val year = yearOfEra + era * 400 + if (month <= 2) 1 else 0
        return Triple(year, month, day)
    }

    private fun daysFromCivil(year: Long, month: Long, day: Long): Long {
        val y = if (month <= 2) year - 1 else year
        val era = y.floorDiv(400L)
        val yearOfEra = y - era * 400
        val monthPrime = if (month > 2) month - 3 else month + 9
        val dayOfYear = (153 * monthPrime + 2) / 5 + day - 1
        val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
        return era * DAYS_PER_400_YEARS + dayOfEra - DAYS_FROM_0000_TO_1970
    }
}
