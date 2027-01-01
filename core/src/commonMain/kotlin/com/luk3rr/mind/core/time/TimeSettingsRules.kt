/*
 * Filename: TimeSettingsRules.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.time

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSettings
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore

private const val META_GOAL = "time.dailyGoalMin"
private const val META_IDLE = "time.idleSeconds"
private const val META_AUTO = "time.autoEnabled"

/** The idle limit of reading, kept in `app.db`: it holds for every workspace and book of this device. */
private const val APP_READING_IDLE = "time.readingIdleSeconds"
private const val DEFAULT_READING_IDLE_SECONDS = 600
private const val MIN_READING_IDLE_SECONDS = 60
private const val MAX_READING_IDLE_SECONDS = 3_600
private const val SECONDS_PER_MINUTE = 60
private const val DEFAULT_GOAL_MIN = 60
private const val DEFAULT_IDLE_SECONDS = 120
private const val MIN_IDLE_SECONDS = 30
private const val MAX_IDLE_SECONDS = 600
private const val MAX_GOAL_MIN = 600
private const val INVALID = "Configuração de tempo inválida."

/** The settings of the study timer: how they are read from `meta`, and the rules for saving them. */
internal object TimeSettingsRules {
    /** The settings a workspace has: a stored value that does not make sense is replaced by the default. */
    fun read(meta: Map<String, String>, app: Map<String, String>): TimeSettings {
        val goal = meta[META_GOAL]?.toIntOrNull()?.takeIf { it >= 0 } ?: DEFAULT_GOAL_MIN
        val idle = meta[META_IDLE]?.toIntOrNull()?.takeIf { it in MIN_IDLE_SECONDS..MAX_IDLE_SECONDS }
        val reading = app[APP_READING_IDLE]?.toIntOrNull()
            ?.takeIf { it in MIN_READING_IDLE_SECONDS..MAX_READING_IDLE_SECONDS }
        return TimeSettings(
            goal.coerceAtMost(MAX_GOAL_MIN),
            idle ?: DEFAULT_IDLE_SECONDS,
            meta[META_AUTO] != "0",
            reading ?: DEFAULT_READING_IDLE_SECONDS,
        )
    }

    /** What is wrong with what was sent; nothing is written while there is any problem. */
    fun problems(input: TimeSaveSettingsInput): List<FieldError> = buildList {
        input.dailyGoalMin?.let {
            if (it !in 0..MAX_GOAL_MIN) add(FieldError("dailyGoalMin", "Informe de 0 a $MAX_GOAL_MIN minutos."))
        }
        input.idleSeconds?.let {
            if (it !in MIN_IDLE_SECONDS..MAX_IDLE_SECONDS) {
                add(FieldError("idleSeconds", "Informe de $MIN_IDLE_SECONDS a $MAX_IDLE_SECONDS segundos."))
            }
        }
        input.readingIdleSeconds?.let {
            if (it !in MIN_READING_IDLE_SECONDS..MAX_READING_IDLE_SECONDS) {
                add(
                    FieldError(
                        "readingIdleSeconds",
                        "Informe de 1 a ${MAX_READING_IDLE_SECONDS / SECONDS_PER_MINUTE} minutos.",
                    ),
                )
            }
        }
    }

    /** Saves what belongs to the workspace. */
    suspend fun save(store: WritableWorkspaceStore, input: TimeSaveSettingsInput) {
        store.write {
            input.dailyGoalMin?.let { saveMeta(META_GOAL, it.toString()) }
            input.idleSeconds?.let { saveMeta(META_IDLE, it.toString()) }
            input.autoEnabled?.let { saveMeta(META_AUTO, if (it) "1" else "0") }
        }
    }

    /** Saves what belongs to the device. */
    suspend fun save(app: AppWritableStore, input: TimeSaveSettingsInput) {
        input.readingIdleSeconds?.let { seconds -> app.write { saveSetting(APP_READING_IDLE, seconds.toString()) } }
    }

    /** The refusal of settings with problems. */
    fun <T> refuse(problems: List<FieldError>): Result<T> = fail(ErrorCode.VALIDATION_ERROR, INVALID, problems)
}

/** The limits the timer of a workspace works with. */
internal val TimeSettings.limits: TimeLimits get() = TimeLimits(idleSeconds, readingIdleSeconds)
