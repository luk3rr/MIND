/*
 * Filename: MemoryWorkspace.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.study

import com.luk3rr.mind.core.reading.PageRanges
import com.luk3rr.mind.core.store.AttemptHistory
import com.luk3rr.mind.core.store.AttemptRow
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.DayAttempts
import com.luk3rr.mind.core.store.DayTotal
import com.luk3rr.mind.core.store.EmptyLibraryReads
import com.luk3rr.mind.core.store.EmptyReviewReads
import com.luk3rr.mind.core.store.EmptyStatsReads
import com.luk3rr.mind.core.store.EmptyStudyReads
import com.luk3rr.mind.core.store.ErrorCardRow
import com.luk3rr.mind.core.store.FacetCounts
import com.luk3rr.mind.core.store.FailureTally
import com.luk3rr.mind.core.store.ItemDetail
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.LibraryReads
import com.luk3rr.mind.core.store.LibraryWriter
import com.luk3rr.mind.core.store.MaterialTotal
import com.luk3rr.mind.core.store.NewAttempt
import com.luk3rr.mind.core.store.NewErrorCard
import com.luk3rr.mind.core.store.NewPretestAttempt
import com.luk3rr.mind.core.store.NewSession
import com.luk3rr.mind.core.store.NotebookReads
import com.luk3rr.mind.core.store.PracticeReads
import com.luk3rr.mind.core.store.PretestHistoryRow
import com.luk3rr.mind.core.store.PretestReads
import com.luk3rr.mind.core.store.PretestRow
import com.luk3rr.mind.core.store.QueueRow
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.store.ReviewReads
import com.luk3rr.mind.core.store.ReviewWriter
import com.luk3rr.mind.core.store.SessionRow
import com.luk3rr.mind.core.store.StatsReads
import com.luk3rr.mind.core.store.StudyReads
import com.luk3rr.mind.core.store.TimeReads
import com.luk3rr.mind.core.store.TopicReads
import com.luk3rr.mind.core.store.TopicRow
import com.luk3rr.mind.core.store.TopicTotal
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore

/** A workspace kept in memory: a write that throws leaves everything as it was, like a transaction. */
internal class MemoryWorkspace(
    items: List<ItemRow> = emptyList(),
    states: List<CardScheduleRow> = emptyList(),
    var settings: Map<String, String> = emptyMap(),
    reads: StudyReads = EmptyStudyReads,
    stats: StatsReads = EmptyStatsReads,
) : WritableWorkspaceStore,
    StudyReads by reads,
    StatsReads by stats,
    LibraryReads by EmptyLibraryReads,
    ReviewReads by EmptyReviewReads,
    PracticeReads,
    PretestReads,
    NotebookReads,
    TopicReads,
    TimeReads {
    /** An interval of studied time kept in memory. */
    data class Interval(
        val id: Long,
        val row: NewSession,
        val endedAt: String = row.endedAt,
        val seconds: Int = row.seconds,
    )

    var intervals: List<Interval> = emptyList()

    /** The pictures stored for the items, by hash, and the payloads the items point to them with. */
    val pictures = linkedMapOf<String, com.luk3rr.mind.core.store.ImageRow>()
    var payloads: List<String> = emptyList()

    override suspend fun imageRow(hash: String) = pictures[hash]

    override suspend fun allImages() = pictures.values.toList()

    override suspend fun itemPayloads() = payloads

    /** The items written by hand or imported. */
    val authored = mutableListOf<com.luk3rr.mind.core.store.NewItem>()
    var topics: Map<Int, String> = emptyMap()
    var materials: Map<Int, String> = emptyMap()
    var itemTopics: Map<Int, Int> = emptyMap()
    private var nextSession = 1L

    /** A question of the practice, with the groups the queue rotates over. */
    data class PracticeItem(val detail: ItemDetail, val topicId: Int? = null, val materialId: Int? = null)

    /** An answer kept in memory, with the id it was given. */
    data class StoredAttempt(val id: Int, val row: NewAttempt)

    var practiceItems: List<PracticeItem> = emptyList()
    var attempts: List<StoredAttempt> = emptyList()
    private var nextAttempt = 1

    /** Pre-test answers kept in memory. */
    var pretest: List<PretestRow> = emptyList()
    var pretestMaterials: Map<Int, Int> = emptyMap()
    var roundOf: Map<Int, String> = emptyMap()

    /** Cards of the error notebook, with the run each belongs to. */
    var errorCards: List<ErrorCardRow> = emptyList()
    var cardOrigins: Map<Int, Int> = emptyMap()
    var notebookRuns: Map<Int?, Int> = emptyMap()
    private var nextItem = 500

    private val rows = items.toMutableList()
    var states: Map<Int, CardScheduleRow> = states.associateBy { it.itemId }
    var reviews: List<ReviewLogRow> = emptyList()
    var updatedAt: Map<Int, String> = emptyMap()
    private var nextId = 1L

    override suspend fun appliedMigrations(): List<String> = emptyList()

    override suspend fun items(): List<ItemRow> = rows

    override suspend fun cardState(itemId: Int): CardScheduleRow? = states[itemId]

    override suspend fun item(id: Int): ItemRow? = rows.firstOrNull { it.id == id }

    override suspend fun materialUid(materialId: Int): String? = "m$materialId"

    override suspend fun meta(): Map<String, String> = settings

    override suspend fun daySeconds(day: String, excludingId: Long?): Map<String, Int> =
        intervals.filter { it.row.day == day && it.id != excludingId }
            .groupBy { it.row.source }.mapValues { (_, list) -> list.sumOf { it.seconds } }

    override suspend fun materialSeconds(day: String, materialId: Int, excludingId: Long?): Int = intervals
        .filter { it.row.day == day && it.row.materialId == materialId && it.row.source == "reading" }
        .filter { it.id != excludingId }
        .sumOf { it.seconds }

    override suspend fun topicExists(id: Int) = id in topics

    override suspend fun topicOfItem(itemId: Int): Int? = itemTopics[itemId]

    override suspend fun materialExists(id: Int) = id in materials

    override suspend fun sessionStart(id: Int): String? = intervals.firstOrNull { it.id == id.toLong() }?.row?.startedAt

    override suspend fun sessions(limit: Int): List<SessionRow> = intervals.sortedByDescending {
        it.id
    }.take(limit).map {
        SessionRow(
            it.id.toInt(),
            it.row.startedAt,
            it.endedAt,
            it.seconds,
            it.row.source,
            it.row.day,
            it.row.topicId?.let(topics::get),
            it.row.materialId?.let(materials::get),
        )
    }

    override suspend fun secondsPerDay(firstDay: String): List<DayTotal> =
        intervals.filter { it.row.day >= firstDay }.groupBy { it.row.day to it.row.source }
            .map { (key, list) -> DayTotal(key.first, key.second, list.sumOf { it.seconds }) }
            .sortedWith(compareBy({ it.day }, { it.source }))

    override suspend fun secondsByTopic(firstDay: String): List<TopicTotal> =
        intervals.filter { it.row.day >= firstDay }.groupBy { it.row.topicId }
            .map { (id, list) -> TopicTotal(id, id?.let(topics::get), list.sumOf { it.seconds }) }
            .sortedBy { it.topicId ?: Int.MIN_VALUE }

    override suspend fun secondsByMaterial(firstDay: String): List<MaterialTotal> =
        intervals.filter { it.row.day >= firstDay && it.row.materialId in materials }.groupBy { it.row.materialId }
            .map { (id, list) -> MaterialTotal(checkNotNull(id), materials.getValue(id), list.sumOf { it.seconds }) }
            .sortedBy { it.materialId }

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T {
        val savedIntervals = intervals
        val savedNextSession = nextSession
        val savedStates = states
        val savedReviews = reviews
        val savedSettings = settings
        val savedUpdated = updatedAt
        val savedId = nextId
        val savedAttempts = attempts
        val savedNextAttempt = nextAttempt
        val savedPretest = pretest
        val savedCards = errorCards
        val savedOrigins = cardOrigins
        val savedRuns = notebookRuns
        val savedNextItem = nextItem
        val savedTopics = topics
        val savedPractice = practiceItems
        return try {
            Writer().block()
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            intervals = savedIntervals
            nextSession = savedNextSession
            states = savedStates
            reviews = savedReviews
            settings = savedSettings
            updatedAt = savedUpdated
            nextId = savedId
            attempts = savedAttempts
            nextAttempt = savedNextAttempt
            pretest = savedPretest
            errorCards = savedCards
            cardOrigins = savedOrigins
            notebookRuns = savedRuns
            nextItem = savedNextItem
            topics = savedTopics
            practiceItems = savedPractice
            throw error
        }
    }

    /** The pages counted as read, by material and study day. */
    val pagesRead = mutableMapOf<Pair<Int, String>, PageRanges>()

    override fun close() = Unit

    private inner class Writer :
        WorkspaceWriter,
        LibraryWriter by NoLibraryWriter,
        ReviewWriter by NoReviewWriter {
        override fun insertImage(row: com.luk3rr.mind.core.store.ImageRow, createdAt: String) {
            pictures.putIfAbsent(row.hash, row)
        }

        override fun deleteImage(hash: String) {
            pictures.remove(hash)
        }

        override fun insertAuthoredRun(origin: String, materialId: Int?, finishedAt: String): Int = 1

        override fun insertItem(item: com.luk3rr.mind.core.store.NewItem): Int {
            authored += item
            return authored.size
        }

        override fun addPages(materialId: Int, day: String, pages: IntRange) {
            val key = materialId to day
            pagesRead[key] = (pagesRead[key] ?: PageRanges.NONE) + pages
        }

        override fun saveCardState(row: CardScheduleRow, updatedAt: String) {
            states = states + (row.itemId to row)
            this@MemoryWorkspace.updatedAt = this@MemoryWorkspace.updatedAt + (row.itemId to updatedAt)
        }

        override fun addReview(entry: ReviewLogRow) {
            reviews = reviews + entry.copy(id = nextId++)
        }

        override fun lastReview(): ReviewLogRow? =
            reviews.maxWithOrNull(compareBy<ReviewLogRow> { it.reviewedAt }.thenBy { it.id ?: 0L })

        override fun reviewedLater(review: ReviewLogRow): Boolean =
            reviews.any { it.itemId == review.itemId && it.reviewedAt > review.reviewedAt }

        override fun restoreCardState(row: CardScheduleRow) {
            states = states + (row.itemId to row)
        }

        override fun deleteCardState(itemId: Int) {
            states = states - itemId
        }

        override fun deleteReview(id: Long) {
            reviews = reviews.filterNot { it.id == id }
        }

        override fun saveMeta(key: String, value: String) {
            settings = settings + (key to value)
        }

        override fun insertSession(row: NewSession): Long {
            val id = nextSession++
            intervals = intervals + Interval(id, row)
            return id
        }

        override fun updateSession(id: Long, endedAt: String, seconds: Int) {
            intervals = intervals.map { if (it.id == id) it.copy(endedAt = endedAt, seconds = seconds) else it }
        }

        override fun deleteSession(id: Long) {
            intervals = intervals.filterNot { it.id == id }
        }

        override fun insertAttempt(row: NewAttempt): Long {
            val id = nextAttempt++
            attempts = attempts + StoredAttempt(id, row)
            return id.toLong()
        }

        private fun change(ids: List<Int>, edit: (NewAttempt) -> NewAttempt) {
            attempts = attempts.map { if (it.id in ids) it.copy(row = edit(it.row)) else it }
        }

        override fun releaseAttempts(ids: List<Int>, at: String) =
            change(ids) { if (it.releaseAt == null) it.copy(releaseAt = at) else it }

        override fun markSeen(ids: List<Int>, at: String) =
            change(ids) { if (it.seenAt == null) it.copy(seenAt = at) else it }

        override fun markSeenNow(ids: List<Int>, at: String) = change(ids) { it.copy(seenAt = at) }

        override fun insertPretestAttempt(row: NewPretestAttempt) {
            pretest = pretest + PretestRow(
                pretest.size + 1,
                row.itemId,
                row.answer,
                row.correct,
                row.confidence,
                row.answeredAt,
            )
            roundOf = roundOf + ((pretest.size) to row.roundId)
        }

        override fun insertNotebookRun(materialId: Int?, at: String): Int {
            val id = nextItem++
            notebookRuns = notebookRuns + (materialId to id)
            return id
        }

        override fun insertErrorCard(card: NewErrorCard): Int {
            val id = nextItem++
            errorCards = errorCards + ErrorCardRow(
                id,
                card.payloadJson,
                null,
                card.sourceTitle,
                card.sourcePage,
                card.quote,
                "error_note",
                card.createdAt,
                null,
            )
            cardOrigins = cardOrigins + (card.originItemId to id)
            return id
        }

        override fun renameTopic(id: Int, name: String) {
            topics = topics + (id to name)
        }

        override fun mergeTopics(sourceId: Int, targetId: Int) {
            practiceItems = practiceItems.map {
                if (it.topicId == sourceId) it.copy(topicId = targetId) else it
            }
            topics = topics - sourceId
        }

        override fun deleteTopic(id: Int) {
            practiceItems = practiceItems.map { if (it.topicId == id) it.copy(topicId = null) else it }
            topics = topics - id
        }

        override fun releaseAbandoned(at: String): Int {
            val waiting = attempts.count { it.row.releaseAt == null }
            attempts = attempts.map { if (it.row.releaseAt == null) it.copy(row = it.row.copy(releaseAt = at)) else it }
            return waiting
        }
    }

    override suspend fun practiceQuestions(filter: CardFilter): List<QueueRow> = practiceItems
        .filter {
            it.detail.kind == "question" && it.detail.status == "approved" &&
                (filter.topicId == null || it.topicId == filter.topicId) &&
                (filter.subtype == null || it.detail.subtype == filter.subtype) &&
                (filter.materialId == null || it.materialId == filter.materialId)
        }
        .map { QueueRow(it.detail.id, it.topicId, it.materialId) }

    override suspend fun attemptHistory(): Map<Int, AttemptHistory> = attempts.groupBy { it.row.itemId }
        .mapValues { (_, list) ->
            val last = list.maxBy { it.id }
            AttemptHistory(last.id.toLong(), last.row.correct, list.size)
        }

    override suspend fun attemptsOn(day: String): DayAttempts {
        val ofDay = attempts.filter { it.row.day == day }
        return DayAttempts(ofDay.size, ofDay.count { it.row.correct })
    }

    override suspend fun questionFacets() = FacetCounts(
        emptyList(),
        emptyList(),
        emptyList(),
        0,
        practiceItems.count { it.detail.kind == "question" && it.detail.status == "approved" },
    )

    override suspend fun itemDetail(id: Int): ItemDetail? = practiceItems.firstOrNull { it.detail.id == id }?.detail

    override suspend fun attempts(ids: List<Int>): List<AttemptRow> = attempts.filter { it.id in ids }.map {
        AttemptRow(it.id, it.row.itemId, it.row.answer, it.row.correct, it.row.confidence, it.row.answeredAt)
    }

    /** Failures of "Errei" per card, from the review log kept in memory. */
    override suspend fun failures(): Map<Int, FailureTally> = reviews.filter { it.rating == 1 }.groupBy { it.itemId }
        .mapValues { (_, list) -> FailureTally(list.size, list.maxOf { it.reviewedAt }) }

    override suspend fun errorCards(topicId: Int?): List<ErrorCardRow> = errorCards + failedCards

    /** Cards that were rated "Errei" but are not made from a question. */
    var failedCards: List<ErrorCardRow> = emptyList()

    override suspend fun cardFor(questionId: Int): Int? = cardOrigins[questionId]

    override suspend fun missedCount(questionId: Int): Int =
        attempts.count { it.row.itemId == questionId && !it.row.correct }

    override suspend fun notebookRun(materialId: Int?): Int? = notebookRuns[materialId]

    override suspend fun topicList(): List<TopicRow> = topics.map { (id, name) ->
        val own = practiceItems.filter { it.topicId == id && it.detail.status == "approved" }
        TopicRow(id, name, own.count { it.detail.kind == "card" }, own.count { it.detail.kind == "question" })
    }.sortedBy { it.name.lowercase() }

    override suspend fun topicNameTaken(lowerName: String, exceptId: Int): Boolean =
        topics.any { (id, name) -> id != exceptId && name.lowercase() == lowerName }

    override suspend fun eligibleQuestions(materialId: Int): List<Int> = practiceItems
        .filter {
            it.detail.kind == "question" && it.detail.status == "approved" && it.materialId == materialId &&
                attempts.none { attempt -> attempt.row.itemId == it.detail.id }
        }
        .map { it.detail.id }

    override suspend fun askedQuestions(): Set<Int> = pretest.map { it.itemId }.toSet()

    override suspend fun pretestRound(roundId: String): List<PretestRow> = pretest.filter { roundOf[it.id] == roundId }

    override suspend fun pretestHistory(materialId: Int): List<PretestHistoryRow> = pretest.filter {
        pretestMaterials[it.itemId] == materialId
    }.map { PretestHistoryRow(roundOf.getValue(it.id), it.correct, it.answeredAt) }

    private fun pending(now: String) =
        attempts.filter { it.row.seenAt == null && it.row.releaseAt != null && it.row.releaseAt <= now }

    override suspend fun pendingAttemptIds(now: String, limit: Int): List<Int> =
        pending(now).sortedWith(compareBy({ it.row.answeredAt }, { it.id })).take(limit).map { it.id }

    override suspend fun pendingFeedbackCount(now: String) = pending(now).size
}

internal fun cardItem(id: Int, kind: String = "card", status: String = "approved") = ItemRow(
    id = id,
    kind = kind,
    subtype = "qa",
    payloadJson = """{"front":"Q$id","back":"A$id"}""",
    status = status,
    topicId = null,
    topic = null,
    materialId = null,
    material = null,
    edited = false,
    createdAt = "2026-01-01T00:00:00.000Z",
    origin = "generated",
    sourceTitle = "Notes",
    sourcePage = 1,
    hasPdf = false,
)

/** A library writer for the in-memory workspace, which has no materials. */
internal object NoReviewWriter : ReviewWriter {
    override fun setItemStatus(id: Int, status: String, approvedAt: String?) = Unit

    override fun recordApproval(itemId: Int, edited: Boolean) = Unit

    override fun recordReviewDiscard(itemId: Int, discarded: Boolean) = Unit

    override fun updateItem(id: Int, payloadJson: String?, topicId: Int?) = Unit

    override fun insertTopic(name: String) = 0
}

internal object NoLibraryWriter : LibraryWriter {
    override fun renameMaterial(id: Int, title: String) = Unit

    override fun setSubject(id: Int, subject: String?) = Unit

    override fun updateChunk(id: Int, role: String?, startsUnit: Int?) = Unit

    override fun renumberUnits(materialId: Int) = Unit

    override fun deleteMaterial(id: Int) = Unit
}
