/*
 * Filename: TimeReportApiImpl.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.contract.BestDay
import com.luk3rr.mind.core.contract.DayTime
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.MaterialTime
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SessionInfo
import com.luk3rr.mind.core.contract.SessionList
import com.luk3rr.mind.core.contract.TimeDeleteSessionInput
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSessionsInput
import com.luk3rr.mind.core.contract.TimeSettings
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStats
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.TopicTime
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.time.TimeEngines
import com.luk3rr.mind.core.time.TimeSettingsRules
import com.luk3rr.mind.core.time.limits
import com.luk3rr.mind.core.time.wire
import com.luk3rr.mind.core.workspaces.WorkspaceRegistry
import kotlin.math.floor

private const val DAY_MS = 86_400_000L
private const val DEFAULT_SESSIONS = 50
private const val HALF = 0.5

/** What the study timer left behind: the settings, the intervals and the time by day, topic and material. */
internal class TimeReportApiImpl(
    private val stores: OpenWorkspaces,
    private val engines: TimeEngines,
    private val registry: WorkspaceRegistry,
) : TimeReportApi {
    override suspend fun settings(input: WorkspaceOnlyInput): Result<TimeSettings> =
        stores.reading(input.workspaceId) { Result.Ok(TimeSettingsRules.read(it.meta(), engines.appValues())) }

    override suspend fun saveSettings(input: TimeSaveSettingsInput): Result<TimeSettings> =
        engines.run(input.workspaceId) { store, engine, _ ->
            val problems = TimeSettingsRules.problems(input)
            if (problems.isNotEmpty()) return@run TimeSettingsRules.refuse(problems)
            if (input.readingIdleSeconds != null) {
                val device = registry.changing { app ->
                    TimeSettingsRules.save(app, input)
                    Result.Ok(Unit)
                }
                if (device is Result.Fail) return@run device
            }
            TimeSettingsRules.save(store, input)
            engine.touch()
            Result.Ok(TimeSettingsRules.read(store.meta(), engines.appValues()))
        }

    override suspend fun stats(input: TimeStatsInput): Result<TimeStats> =
        engines.run(input.workspaceId) { store, engine, settings ->
            store.write { engine.save(this, settings.limits) }
            Result.Ok(statsOf(store, input.days))
        }

    private suspend fun statsOf(store: WorkspaceStore, days: Int): TimeStats {
        val now = engines.clock()
        val list = (days - 1 downTo 0).map { back -> StudyDay.of(now - back * DAY_MS, engines.tz) }
        val first = list.first()
        val byDay = list.associateWith { mutableMapOf<String, Int>() }
        for (row in store.secondsPerDay(first)) byDay[row.day]?.merge(row.source, row.seconds, Int::plus)
        val rows =
            list.map { day ->
                val seconds = byDay.getValue(day)
                fun of(source: TimeSource) = seconds[source.wire()] ?: 0
                DayTime(
                    day,
                    of(TimeSource.CARDS),
                    of(TimeSource.PRACTICE),
                    of(TimeSource.READING),
                    of(TimeSource.MANUAL),
                )
            }
        val totals = rows.map { it.cards + it.practice + it.reading + it.manual }
        val total = totals.sum()
        var best: BestDay? = null
        rows.forEachIndexed { index, row ->
            val seconds = totals[index]
            if (seconds > 0 && (best == null || seconds > best.seconds)) best = BestDay(row.day, seconds)
        }
        return TimeStats(
            totalSeconds = total,
            avgPerDaySeconds = floor(total.toDouble() / days + HALF).toInt(),
            bestDay = best,
            byDay = rows,
            byTopic = store.secondsByTopic(first).filter { it.seconds > 0 }.sortedByDescending { it.seconds }
                .map { TopicTime(it.topicId, it.name, it.seconds) },
            byMaterial = store.secondsByMaterial(first).filter { it.seconds > 0 }.sortedByDescending { it.seconds }
                .map { MaterialTime(it.materialId, it.title, it.seconds) },
        )
    }

    override suspend fun sessions(input: TimeSessionsInput): Result<SessionList> =
        stores.reading(input.workspaceId) { store ->
            Result.Ok(
                SessionList(
                    store.sessions(input.limit ?: DEFAULT_SESSIONS).map {
                        SessionInfo(
                            it.id,
                            it.startedAt,
                            it.endedAt,
                            it.seconds,
                            TimeSource.entries.first { s ->
                                s.wire() ==
                                    it.source
                            },
                            it.day,
                            it.topicName,
                            it.materialTitle,
                        )
                    },
                ),
            )
        }

    override suspend fun deleteSession(input: TimeDeleteSessionInput): Result<EmptyOutput> =
        engines.run(input.workspaceId) { store, engine, _ ->
            when {
                !store.sessionExists(input.id) -> fail(ErrorCode.SESSION_NOT_FOUND, "Sessão não encontrada.")

                engine.open?.id == input.id.toLong() ->
                    fail(ErrorCode.VALIDATION_ERROR, "Encerre a sessão antes de apagar este intervalo.")

                else -> {
                    store.write { deleteSession(input.id.toLong()) }
                    engine.touch()
                    Result.Ok(EmptyOutput())
                }
            }
        }
}
