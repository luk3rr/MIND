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
import com.luk3rr.mind.core.contract.TimeEditSessionInput
import com.luk3rr.mind.core.contract.TimeSaveSettingsInput
import com.luk3rr.mind.core.contract.TimeSessionsInput
import com.luk3rr.mind.core.contract.TimeSettings
import com.luk3rr.mind.core.contract.TimeSource
import com.luk3rr.mind.core.contract.TimeStats
import com.luk3rr.mind.core.contract.TimeStatsInput
import com.luk3rr.mind.core.contract.TopicTime
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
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
private const val MS_PER_SECOND = 1_000L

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
            val upTo = input.offset + limit
            val own = store.sessions(upTo).map {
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
            val books = engines.books.sessions().take(upTo).map {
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
            val merged = (own + books).sortedByDescending { it.startedAt }
            Result.Ok(SessionList(merged.drop(input.offset).take(limit)))
        }

    override suspend fun deleteSession(input: TimeDeleteSessionInput): Result<EmptyOutput> =
        onInterval(input.workspaceId, input.id, input.ofBook, "apagar") { store, _ ->
            if (!input.ofBook) {
                store.write { deleteSession(input.id.toLong()) }
                Result.Ok(EmptyOutput())
            } else {
                engines.books.delete(input.id.toLong()).empty()
            }
        }

    override suspend fun editSession(input: TimeEditSessionInput): Result<EmptyOutput> =
        onInterval(input.workspaceId, input.id, input.ofBook, "corrigir") { store, startedAt ->
            val end = Iso.format(Iso.parse(startedAt) + input.seconds * MS_PER_SECOND)
            if (!input.ofBook) {
                store.write { updateSession(input.id.toLong(), end, input.seconds) }
                Result.Ok(EmptyOutput())
            } else {
                engines.books.edit(input.id.toLong(), end, input.seconds).empty()
            }
        }

    /** Runs [change] on an interval that exists and is closed, given when it started. */
    private suspend fun onInterval(
        workspaceId: Int,
        id: Int,
        ofBook: Boolean,
        /** What the person is trying to do, for the refusal of the interval that is still open. */
        doing: String,
        change: suspend (WritableWorkspaceStore, String) -> Result<EmptyOutput>,
    ): Result<EmptyOutput> = engines.run(workspaceId) { store, engine, _ ->
        val counting = if (ofBook) engines.books.engine else engine
        val startedAt = if (ofBook) {
            engines.books.sessions().firstOrNull { it.id == id.toLong() }?.startedAt
        } else {
            store.sessionStart(id)
        }
        when {
            startedAt == null -> fail(ErrorCode.SESSION_NOT_FOUND, "Sessão não encontrada.")

            counting.open?.id == id.toLong() ->
                fail(ErrorCode.VALIDATION_ERROR, "Encerre a sessão antes de $doing este intervalo.")

            else -> change(store, startedAt).also { engine.touch() }
        }
    }

    private fun Result<Unit>.empty(): Result<EmptyOutput> = when (this) {
        is Result.Ok -> Result.Ok(EmptyOutput())
        is Result.Fail -> this
    }
}
