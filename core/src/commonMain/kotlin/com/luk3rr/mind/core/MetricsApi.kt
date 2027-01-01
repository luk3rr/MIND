/*
 * Filename: MetricsApi.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.acervo.AcervoSession
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.metrics.DayPages
import com.luk3rr.mind.core.metrics.DocKey
import com.luk3rr.mind.core.metrics.Document
import com.luk3rr.mind.core.metrics.ReadingFacts
import com.luk3rr.mind.core.metrics.ReviewFacts
import com.luk3rr.mind.core.metrics.TimeSlice
import com.luk3rr.mind.core.metrics.WorkspaceFacts
import com.luk3rr.mind.core.metrics.WorkspaceReviews
import com.luk3rr.mind.core.reading.PageRanges
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.time.TimeSettingsRules
import com.luk3rr.mind.core.time.wire

/** The read-only facts the study metrics are computed from, across workspaces and the catalog of books. */
interface MetricsApi {
    /** Everything recorded, of every workspace (archived ones included) and of the books. */
    suspend fun facts(): Result<ReadingFacts>

    /** When each material of an open workspace marked as read was marked, by material. */
    suspend fun readDates(workspaceId: Int): Result<Map<Int, String>>

    /** The cards due by the end of today and the answers from [firstDay] on, of every workspace. */
    suspend fun reviews(firstDay: String): Result<ReviewFacts> =
        Result.Ok(ReviewFacts("", "", emptyList(), emptyList()))
}

/** A core that records nothing. */
object NoMetrics : MetricsApi {
    override suspend fun facts(): Result<ReadingFacts> =
        Result.Ok(ReadingFacts(emptyList(), emptyMap(), emptyList(), emptyList(), null, emptyList()))

    override suspend fun readDates(workspaceId: Int): Result<Map<Int, String>> = Result.Ok(emptyMap())
}

private val READING = com.luk3rr.mind.core.contract.TimeSource.READING.wire()
private const val PDF = "pdf"
private const val DAY_MS = 86_400_000L

private fun <K> dates(stamps: Map<K, Long>): Map<K, String> = stamps.mapValues { Iso.format(it.value) }

internal class MetricsService(
    private val core: CoreApi,
    private val stores: OpenWorkspaces,
    private val acervo: AcervoSession,
    private val clock: Clock,
    private val tz: TzOffset,
) : MetricsApi {
    private class Gathered {
        val workspaces = mutableListOf<WorkspaceFacts>()
        val documents = mutableMapOf<DocKey, Document>()
        val pages = mutableMapOf<Pair<String, DocKey>, PageRanges>()
        val time = mutableListOf<TimeSlice>()
        val unavailable = mutableListOf<String>()

        fun addPages(day: String, doc: DocKey, ranges: String) {
            val key = day to doc
            pages[key] = (pages[key] ?: PageRanges.NONE) + PageRanges.parse(ranges)
        }
    }

    override suspend fun readDates(workspaceId: Int): Result<Map<Int, String>> =
        stores.reading(workspaceId) { Result.Ok(dates(it.readStamps())) }

    override suspend fun reviews(firstDay: String): Result<ReviewFacts> {
        val list = when (val found = core.listWorkspaces()) {
            is Result.Fail -> return found
            is Result.Ok -> found.data
        }
        val end = StudyDay.end(clock(), tz)
        val dayEnd = Iso.format(end)
        val workspaces = mutableListOf<WorkspaceReviews>()
        val unavailable = eachWorkspace(list.workspaces + list.archived) { info, store ->
            workspaces += WorkspaceReviews(
                info.id,
                info.name,
                info.archivedAt != null,
                store.dueCardTimes(dayEnd),
                store.answersByDay(firstDay),
            )
        }
        return Result.Ok(ReviewFacts(Iso.format(end - DAY_MS), dayEnd, workspaces, unavailable))
    }

    /** Runs [read] over each workspace; returns what to say of the ones that could not be read. */
    private suspend fun eachWorkspace(
        workspaces: List<WorkspaceInfo>,
        read: suspend (WorkspaceInfo, WorkspaceStore) -> Unit,
    ): List<String> = workspaces.mapNotNull { info ->
        val opened = core.openWorkspace(info.id)
        val outcome = if (opened is Result.Fail) {
            opened
        } else {
            stores.reading(info.id) { store ->
                read(info, store)
                Result.Ok(Unit)
            }
        }
        (outcome as? Result.Fail)?.let { "Workspace ${info.name}: ${it.error.message}" }
    }

    override suspend fun facts(): Result<ReadingFacts> {
        val list = when (val found = core.listWorkspaces()) {
            is Result.Fail -> return found
            is Result.Ok -> found.data
        }
        val gathered = Gathered()
        gathered.unavailable += eachWorkspace(list.workspaces + list.archived) { info, store ->
            gathered.workspace(info.id, info.name, info.archivedAt != null, store)
        }
        gathered.books()
        val pages = gathered.pages.map { (key, ranges) -> DayPages(key.first, key.second, ranges) }
            .sortedBy { it.day }
        return Result.Ok(
            ReadingFacts(
                gathered.workspaces,
                gathered.documents,
                pages,
                gathered.time,
                pages.firstOrNull()?.day,
                gathered.unavailable,
            ),
        )
    }

    private suspend fun Gathered.workspace(id: Int, name: String, archived: Boolean, store: WorkspaceStore) {
        val goal = TimeSettingsRules.read(store.meta(), emptyMap()).dailyGoalMin
        workspaces += WorkspaceFacts(id, name, archived, goal)
        val readAt = dates(store.readStamps())
        for (row in store.materials()) {
            val key = DocKey.Material(id, row.id)
            val read = row.read && row.kind == PDF
            documents[key] = Document(
                key,
                row.title,
                row.kind,
                row.status,
                row.pageCount,
                row.lastPage.takeIf { row.kind == PDF },
                read,
                readAt[row.id].takeIf { read },
            )
        }
        store.pageProgress().forEach { addPages(it.day, DocKey.Material(id, it.materialId), it.ranges) }
        store.studyDays().forEach { row ->
            val doc = row.materialId?.let { DocKey.Material(id, it) }
            time += TimeSlice(row.day, row.source, id, doc, row.seconds)
        }
    }

    private suspend fun Gathered.books() {
        val rows = when (val read = acervo.read()) {
            is Result.Fail -> {
                unavailable += "Acervo: ${read.error.message}"
                return
            }

            is Result.Ok -> read.data.first
        }
        val readAt = dates((acervo.readStamps() as? Result.Ok)?.data.orEmpty())
        for (book in rows.books) {
            val key = DocKey.Book(book.uid)
            val state = rows.states.firstOrNull { it.bookUid == book.uid && it.openedAt != null }
            val file = rows.files.firstOrNull { it.bookUid == book.uid && it.format == PDF }
            val read = rows.read[book.uid] == true
            documents[key] = Document(
                key,
                book.customTitle ?: book.title,
                book.format,
                null,
                file?.pages ?: book.pages,
                state?.page,
                read,
                readAt[book.uid].takeIf { read },
            )
        }
        (acervo.pageProgress("") as? Result.Ok)?.data.orEmpty()
            .forEach { addPages(it.day, DocKey.Book(it.bookUid), it.ranges) }
        (acervo.readingSessions("") as? Result.Ok)?.data.orEmpty()
            .groupBy { it.day to it.bookUid }
            .forEach { (key, sessions) ->
                time += TimeSlice(key.first, READING, null, DocKey.Book(key.second), sessions.sumOf { it.seconds })
            }
    }
}
