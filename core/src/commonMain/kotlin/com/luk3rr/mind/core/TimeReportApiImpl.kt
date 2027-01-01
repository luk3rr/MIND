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
import com.luk3rr.mind.core.store.BookSessionRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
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
            engines.onBooks { writer, books, limits -> books.save(writer, limits) }
            Result.Ok(statsOf(store, input.days))
        }

    private suspend fun statsOf(store: WorkspaceStore, days: Int): TimeStats {
        val now = engines.clock()
        val list = (days - 1 downTo 0).map { back -> StudyDay.of(now - back * DAY_MS, engines.tz) }
        val first = list.first()
        val byDay = list.associateWith { mutableMapOf<String, Int>() }
        for (row in store.secondsPerDay(first)) byDay[row.day]?.merge(row.source, row.seconds, Int::plus)
        val books = engines.books.sessions(first)
        for (row in books) byDay[row.day]?.merge(TimeSource.READING.wire(), row.seconds, Int::plus)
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
            byTopic = byTopic(store, first, books),
            byMaterial = byMaterial(store, first, books),
        )
    }

    /** A book has no topic, so its time goes with the rest of the time without one. */
    private suspend fun byTopic(store: WorkspaceStore, first: String, books: List<BookSessionRow>): List<TopicTime> {
        val topics = store.secondsByTopic(first).map { TopicTime(it.topicId, it.name, it.seconds) }
        val read = books.sumOf { it.seconds }
        val without = TopicTime(null, null, read + topics.filter { it.topicId == null }.sumOf { it.seconds })
        return (topics.filter { it.topicId != null } + without)
            .filter { it.seconds > 0 }.sortedByDescending { it.seconds }
    }

    private suspend fun byMaterial(
        store: WorkspaceStore,
        first: String,
        books: List<BookSessionRow>,
    ): List<MaterialTime> {
        val materials = store.secondsByMaterial(first).map { MaterialTime(it.materialId, it.title, it.seconds) }
        val read = books.groupBy { it.bookUid }.map { (uid, rows) ->
            MaterialTime(null, rows.first().bookTitle, rows.sumOf { it.seconds }, uid)
        }
        return (materials + read).filter { it.seconds > 0 }.sortedByDescending { it.seconds }
    }

    override suspend fun sessions(input: TimeSessionsInput): Result<SessionList> =
        stores.reading(input.workspaceId) { store ->
            val limit = input.limit ?: DEFAULT_SESSIONS
            val own = store.sessions(limit).map {
                SessionInfo(
                    it.id,
                    it.startedAt,
                    it.endedAt,
                    it.seconds,
                    TimeSource.entries.first { s -> s.wire() == it.source },
                    it.day,
                    it.topicName,
                    it.materialTitle,
                )
            }
            val books = engines.books.sessions().take(limit).map {
                SessionInfo(
                    it.id.toInt(),
                    it.startedAt,
                    it.endedAt,
                    it.seconds,
                    TimeSource.READING,
                    it.day,
                    null,
                    it.bookTitle,
                    it.bookUid,
                )
            }
            Result.Ok(SessionList((own + books).sortedByDescending { it.startedAt }.take(limit)))
        }

    override suspend fun deleteSession(input: TimeDeleteSessionInput): Result<EmptyOutput> =
        engines.run(input.workspaceId) { store, engine, _ ->
            val counting = if (input.ofBook) engines.books.engine else engine
            when {
                !input.ofBook && !store.sessionExists(input.id) ->
                    fail(ErrorCode.SESSION_NOT_FOUND, "Sessão não encontrada.")

                counting.open?.id == input.id.toLong() ->
                    fail(ErrorCode.VALIDATION_ERROR, "Encerre a sessão antes de apagar este intervalo.")

                else -> {
                    val result = delete(store, input)
                    engine.touch()
                    result
                }
            }
        }

    private suspend fun delete(store: WritableWorkspaceStore, input: TimeDeleteSessionInput): Result<EmptyOutput> {
        if (!input.ofBook) {
            store.write { deleteSession(input.id.toLong()) }
            return Result.Ok(EmptyOutput())
        }
        return when (val result = engines.books.delete(input.id.toLong())) {
            is Result.Ok -> Result.Ok(EmptyOutput())
            is Result.Fail -> result
        }
    }
}
