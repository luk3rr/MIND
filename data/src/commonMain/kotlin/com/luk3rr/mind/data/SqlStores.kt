/*
 * Filename: SqlStores.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.reading.PageRanges
import com.luk3rr.mind.core.store.AnalysisWriter
import com.luk3rr.mind.core.store.AppStore
import com.luk3rr.mind.core.store.AppWritableStore
import com.luk3rr.mind.core.store.AppWriter
import com.luk3rr.mind.core.store.AttemptHistory
import com.luk3rr.mind.core.store.AttemptRow
import com.luk3rr.mind.core.store.AttemptWriter
import com.luk3rr.mind.core.store.AuthoringReads
import com.luk3rr.mind.core.store.AuthoringWriter
import com.luk3rr.mind.core.store.CardFilter
import com.luk3rr.mind.core.store.CardScheduleRow
import com.luk3rr.mind.core.store.ChatReads
import com.luk3rr.mind.core.store.ChatWriter
import com.luk3rr.mind.core.store.ConfidenceTally
import com.luk3rr.mind.core.store.ConfidentWrong
import com.luk3rr.mind.core.store.DayAnswers
import com.luk3rr.mind.core.store.DayAttempts
import com.luk3rr.mind.core.store.DayReviews
import com.luk3rr.mind.core.store.DayTotal
import com.luk3rr.mind.core.store.ErrorCardRow
import com.luk3rr.mind.core.store.FacetCounts
import com.luk3rr.mind.core.store.FailureTally
import com.luk3rr.mind.core.store.GenerationReads
import com.luk3rr.mind.core.store.GenerationWriter
import com.luk3rr.mind.core.store.ImageReads
import com.luk3rr.mind.core.store.ImageWriter
import com.luk3rr.mind.core.store.ImportReads
import com.luk3rr.mind.core.store.ItemDetail
import com.luk3rr.mind.core.store.ItemRow
import com.luk3rr.mind.core.store.LibraryCounts
import com.luk3rr.mind.core.store.LibraryReads
import com.luk3rr.mind.core.store.LibraryWriter
import com.luk3rr.mind.core.store.MaterialFigures
import com.luk3rr.mind.core.store.MaterialImportWriter
import com.luk3rr.mind.core.store.MaterialItem
import com.luk3rr.mind.core.store.MaterialTotal
import com.luk3rr.mind.core.store.NamedCount
import com.luk3rr.mind.core.store.NewAttempt
import com.luk3rr.mind.core.store.NewErrorCard
import com.luk3rr.mind.core.store.NewPretestAttempt
import com.luk3rr.mind.core.store.NewSession
import com.luk3rr.mind.core.store.NotebookReads
import com.luk3rr.mind.core.store.NotebookWriter
import com.luk3rr.mind.core.store.PageProgressRow
import com.luk3rr.mind.core.store.PageProgressWriter
import com.luk3rr.mind.core.store.PerDay
import com.luk3rr.mind.core.store.PracticeReads
import com.luk3rr.mind.core.store.PretestHistoryRow
import com.luk3rr.mind.core.store.PretestReads
import com.luk3rr.mind.core.store.PretestRow
import com.luk3rr.mind.core.store.PretestWriter
import com.luk3rr.mind.core.store.QueueCounts
import com.luk3rr.mind.core.store.QueueRow
import com.luk3rr.mind.core.store.ReviewLogRow
import com.luk3rr.mind.core.store.ReviewReads
import com.luk3rr.mind.core.store.ReviewWriter
import com.luk3rr.mind.core.store.ReviewedCard
import com.luk3rr.mind.core.store.SessionRow
import com.luk3rr.mind.core.store.SettingsReads
import com.luk3rr.mind.core.store.SettingsWriter
import com.luk3rr.mind.core.store.StatsReads
import com.luk3rr.mind.core.store.StudyDayRow
import com.luk3rr.mind.core.store.StudyReads
import com.luk3rr.mind.core.store.SummaryCounts
import com.luk3rr.mind.core.store.Tally
import com.luk3rr.mind.core.store.TimeReads
import com.luk3rr.mind.core.store.TopicFigures
import com.luk3rr.mind.core.store.TopicReads
import com.luk3rr.mind.core.store.TopicRow
import com.luk3rr.mind.core.store.TopicTotal
import com.luk3rr.mind.core.store.TopicWriter
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.data.app.AppDatabase
import com.luk3rr.mind.data.exchange.RowExchange
import com.luk3rr.mind.data.exchange.WORKSPACE_RULES
import com.luk3rr.mind.data.workspace.WorkspaceDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** `app.db` over a SQLDelight driver. */
open class SqlAppStore(private val driver: SqlDriver) :
    AppStore,
    SettingsReads by SqlSettingsReads(driver) {
    internal val database = AppDatabase(driver)

    override suspend fun workspaces(): List<WorkspaceRow> =
        database.workspaceQueries.selectAll { id, name, _, folder, createdAt, archivedAt ->
            WorkspaceRow(id.toInt(), name, folder, createdAt, archivedAt)
        }.executeAsList()

    override suspend fun nameKeyTaken(key: String, exceptId: Int?): Boolean =
        database.workspaceQueries.nameKeyTaken(key, exceptId?.toLong()).executeAsOne() > 0L

    override suspend fun appliedMigrations(): List<String> = driver.appliedMigrationIds()

    override fun close() = driver.close()
}

/** `app.db` over a connection that may write. */
class SqlWritableAppStore(private val driver: SqlDriver) :
    SqlAppStore(driver),
    AppWritableStore {
    private val lock = Mutex()

    override suspend fun <T> write(block: AppWriter.() -> T): T = lock.withLock {
        database.transactionWithResult { SqlAppWriter(database, driver).block() }
    }
}

private class SqlAppWriter(private val database: AppDatabase, driver: SqlDriver) :
    AppWriter,
    SettingsWriter by SqlSettingsWriter(driver) {
    override fun insertWorkspace(name: String, nameKey: String, folder: String, createdAt: String): Int {
        database.workspaceQueries.insert(name, nameKey, folder, createdAt)
        return database.workspaceQueries.lastId().executeAsOne().toInt()
    }

    override fun renameWorkspace(id: Int, name: String, nameKey: String) {
        database.workspaceQueries.rename(name, nameKey, id.toLong())
    }

    override fun archiveWorkspace(id: Int, at: String?) {
        if (at == null) {
            database.workspaceQueries.unarchive(id.toString())
        } else {
            database.workspaceQueries.archive(id.toString(), at)
        }
    }

    override fun deleteWorkspace(id: Int) {
        database.workspaceQueries.unarchive(id.toString())
        database.workspaceQueries.delete(id.toLong())
    }
}

/** One row of the item catalog query, as the core wants it. */
@Suppress("LongParameterList")
private fun itemRow(
    id: Long,
    kind: String,
    subtype: String,
    payloadJson: String,
    status: String,
    topicId: Long?,
    topicName: String?,
    materialId: Long?,
    materialTitle: String?,
    edited: Long,
    createdAt: String,
    origin: String,
    sourceTitle: String,
    sourcePage: Long?,
    hasPdf: Long,
) = ItemRow(
    id = id.toInt(),
    kind = kind,
    subtype = subtype,
    payloadJson = payloadJson,
    status = status,
    topicId = topicId?.toInt(),
    topic = topicName,
    materialId = materialId?.toInt(),
    material = materialTitle,
    edited = edited != 0L,
    createdAt = createdAt,
    origin = origin,
    sourceTitle = sourceTitle,
    sourcePage = sourcePage?.toInt(),
    hasPdf = hasPdf != 0L,
)

/** The reads of the study queue, the counts and the summary over a workspace database. */
internal class SqlStudyReads(private val database: WorkspaceDatabase, private val lock: Mutex) : StudyReads {
    private fun queueRow(itemId: Long, topicId: Long?, materialId: Long?) =
        QueueRow(itemId.toInt(), topicId?.toInt(), materialId?.toInt())

    override suspend fun dueLearning(cutoff: String, filter: CardFilter, limit: Int): List<QueueRow> = lock.withLock {
        database.queueQueries.dueLearning(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
            cutoff,
            limit.toLong(),
            ::queueRow,
        ).executeAsList()
    }

    override suspend fun dueReview(cutoff: String, filter: CardFilter, limit: Int): List<QueueRow> = lock.withLock {
        database.queueQueries.dueReview(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
            cutoff,
            limit.toLong(),
            ::queueRow,
        ).executeAsList()
    }

    override suspend fun unseen(filter: CardFilter, limit: Int): List<QueueRow> = lock.withLock {
        database.queueQueries.unseen(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
            limit.toLong(),
            ::queueRow,
        ).executeAsList()
    }

    override suspend fun queueCounts(learningCutoff: String, reviewCutoff: String, filter: CardFilter): QueueCounts =
        lock.withLock {
            val queries = database.queueQueries
            val topic = filter.topicId?.toLong()
            val material = filter.materialId?.toLong()
            QueueCounts(
                learning = queries.countLearning(
                    topic,
                    filter.subtype,
                    material,
                    learningCutoff,
                ).executeAsOne().toInt(),
                review = queries.countReview(topic, filter.subtype, material, reviewCutoff).executeAsOne().toInt(),
                unseen = queries.countUnseen(topic, filter.subtype, material).executeAsOne().toInt(),
            )
        }

    override suspend fun waitingDue(after: String, until: String, filter: CardFilter): List<String> = lock.withLock {
        database.queueQueries.waitingDue(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
            after,
            until,
        ).executeAsList()
    }

    override suspend fun dayReviews(day: String): DayReviews = lock.withLock {
        DayReviews(
            reviewed = database.queueQueries.reviewedOn(day).executeAsOne().toInt(),
            newStudied = database.queueQueries.newStudiedOn(day).executeAsOne().toInt(),
        )
    }

    override suspend fun facets(): FacetCounts = lock.withLock { database.facetsOf("card") }

    override suspend fun libraryCounts(now: String): LibraryCounts = lock.withLock {
        LibraryCounts(
            materials = database.queueQueries.countMaterials().executeAsOne().toInt(),
            cards = database.queueQueries.countApproved("card").executeAsOne().toInt(),
            questions = database.queueQueries.countApproved("question").executeAsOne().toInt(),
            pendingFeedback = database.attemptQueries.pendingFeedback(now).executeAsOne().toInt(),
        )
    }
}

/** The options of the filters for the approved items of one kind (`card` or `question`). */
internal fun WorkspaceDatabase.facetsOf(kind: String): FacetCounts {
    val queries = queueQueries
    return FacetCounts(
        topics = queries.facetTopics(kind) { id, name, total ->
            NamedCount(id.toInt(), name, total.toInt())
        }.executeAsList(),
        materials = queries.facetMaterials(kind) { id, title, total ->
            NamedCount(id.toInt(), title, total.toInt())
        }.executeAsList(),
        subtypes = queries.facetSubtypes(kind) { subtype, total ->
            NamedCount(null, subtype, total.toInt())
        }.executeAsList(),
        cards = queries.countApproved("card").executeAsOne().toInt(),
        questions = queries.countApproved("question").executeAsOne().toInt(),
    )
}

/** The reads of the practice over a workspace database. */
internal class SqlPracticeReads(private val database: WorkspaceDatabase, private val lock: Mutex) : PracticeReads {
    override suspend fun practiceQuestions(filter: CardFilter): List<QueueRow> = lock.withLock {
        database.queueQueries.practiceQuestions(
            filter.topicId?.toLong(),
            filter.subtype,
            filter.materialId?.toLong(),
        ) { id, topicId, materialId ->
            QueueRow(id.toInt(), topicId?.toInt(), materialId?.toInt())
        }.executeAsList()
    }

    override suspend fun attemptHistory(): Map<Int, AttemptHistory> = lock.withLock {
        database.attemptQueries.history { itemId, lastId, correct, attempts ->
            itemId.toInt() to AttemptHistory(lastId, correct != 0L, attempts.toInt())
        }.executeAsList().toMap()
    }

    override suspend fun attemptsOn(day: String): DayAttempts = lock.withLock {
        database.attemptQueries.attemptsOnDay(day) { answered, correct ->
            DayAttempts(answered.toInt(), correct?.toInt() ?: 0)
        }.executeAsOne()
    }

    override suspend fun questionFacets(): FacetCounts = lock.withLock { database.facetsOf("question") }

    override suspend fun itemDetail(id: Int): ItemDetail? = lock.withLock {
        database.itemQueries.itemDetail(id.toLong()) {
                itemId,
                runId,
                kind,
                subtype,
                payload,
                status,
                topic,
                sourceTitle,
                sourcePage,
                quote,
                chunkId,
                topicId,
                runMaterial,
                pdfMaterial,
            ->
            ItemDetail(
                itemId.toInt(),
                runId.toInt(),
                kind,
                subtype,
                payload,
                status,
                topic,
                sourceTitle,
                sourcePage?.toInt(),
                quote,
                chunkId?.toInt(),
                pdfMaterial?.toInt(),
                topicId?.toInt(),
                runMaterial?.toInt(),
            )
        }.executeAsOneOrNull()
    }

    override suspend fun attempts(ids: List<Int>): List<AttemptRow> = lock.withLock {
        database.attemptQueries.byIds(ids.map { it.toLong() }) { id, itemId, answer, correct, confidence, answeredAt ->
            AttemptRow(id.toInt(), itemId.toInt(), answer, correct != 0L, confidence?.toInt(), answeredAt)
        }.executeAsList()
    }

    override suspend fun pendingAttemptIds(now: String, limit: Int): List<Int> = lock.withLock {
        database.attemptQueries.pendingIds(now, limit.toLong()).executeAsList().map { it.toInt() }
    }

    override suspend fun pendingFeedbackCount(now: String): Int =
        lock.withLock { database.attemptQueries.pendingFeedback(now).executeAsOne().toInt() }
}

/** The reads of the pre-test over a workspace database. */
internal class SqlPretestReads(private val database: WorkspaceDatabase, private val lock: Mutex) : PretestReads {
    override suspend fun eligibleQuestions(materialId: Int): List<Int> = lock.withLock {
        database.pretestAttemptQueries.eligible(materialId.toLong()).executeAsList().map { it.toInt() }
    }

    override suspend fun askedQuestions(): Set<Int> = lock.withLock {
        database.pretestAttemptQueries.askedItems().executeAsList().map { it.toInt() }.toSet()
    }

    override suspend fun pretestRound(roundId: String): List<PretestRow> = lock.withLock {
        database.pretestAttemptQueries.byRound(roundId) { id, itemId, answer, correct, confidence, answeredAt ->
            PretestRow(id.toInt(), itemId.toInt(), answer, correct != 0L, confidence?.toInt(), answeredAt)
        }.executeAsList()
    }

    override suspend fun pretestHistory(materialId: Int): List<PretestHistoryRow> = lock.withLock {
        database.pretestAttemptQueries.historyRows(materialId.toLong()) { roundId, correct, answeredAt ->
            PretestHistoryRow(roundId, correct != 0L, answeredAt)
        }.executeAsList()
    }
}

/** The reads of the error notebook over a workspace database. */
internal class SqlNotebookReads(private val database: WorkspaceDatabase, private val lock: Mutex) : NotebookReads {
    override suspend fun failures(): Map<Int, FailureTally> = lock.withLock {
        database.notebookQueries.failures { itemId, total, last ->
            itemId.toInt() to FailureTally(total.toInt(), last.orEmpty())
        }.executeAsList().toMap()
    }

    override suspend fun errorCards(topicId: Int?): List<ErrorCardRow> = lock.withLock {
        database.notebookQueries.errorCards(topicId?.toLong()) {
                id,
                payload,
                topic,
                sourceTitle,
                sourcePage,
                quote,
                origin,
                createdAt,
                pdfMaterial,
            ->
            ErrorCardRow(
                id.toInt(),
                payload,
                topic,
                sourceTitle,
                sourcePage?.toInt(),
                quote,
                origin,
                createdAt,
                pdfMaterial?.toInt(),
            )
        }.executeAsList()
    }

    override suspend fun cardFor(questionId: Int): Int? = lock.withLock {
        database.notebookQueries.cardFor(questionId.toLong()).executeAsOneOrNull()?.toInt()
    }

    override suspend fun missedCount(questionId: Int): Int = lock.withLock {
        database.notebookQueries.missedCount(questionId.toLong()).executeAsOne().toInt()
    }

    override suspend fun notebookRun(materialId: Int?): Int? = lock.withLock {
        database.notebookQueries.notebookRun(materialId?.toLong()).executeAsOneOrNull()?.toInt()
    }
}

/** The reads of the topics over a workspace database. */
internal class SqlTopicReads(private val database: WorkspaceDatabase, private val lock: Mutex) : TopicReads {
    override suspend fun topicList(): List<TopicRow> = lock.withLock {
        val counts =
            database.topicQueries.approvedPerTopic { topicId, kind, total ->
                (checkNotNull(topicId).toInt() to kind) to total.toInt()
            }.executeAsList().toMap()
        database.topicQueries.topics { id, name ->
            TopicRow(id.toInt(), name, counts[id.toInt() to "card"] ?: 0, counts[id.toInt() to "question"] ?: 0)
        }.executeAsList()
    }

    override suspend fun topicNameTaken(lowerName: String, exceptId: Int): Boolean = lock.withLock {
        database.topicQueries.nameTaken(lowerName, exceptId.toLong()).executeAsOne() > 0L
    }
}

/** The writes of the topics over a workspace database. */
private class SqlTopicWriter(private val database: WorkspaceDatabase, private val driver: SqlDriver) : TopicWriter {
    override fun renameTopic(id: Int, name: String) {
        database.topicQueries.rename(name, id.toLong())
    }

    override fun mergeTopics(sourceId: Int, targetId: Int) {
        database.topicQueries.moveItems(targetId.toLong(), sourceId.toLong())
        deleteTopic(sourceId)
        // What other devices point at the topic that goes follows it too.
        driver.run(
            "UPDATE topic SET merged_into = (SELECT uid FROM live_topic WHERE id = ?) WHERE id = ?",
            listOf(targetId, sourceId),
        )
    }

    override fun deleteTopic(id: Int) {
        driver.markDeleted("topic", "id = ?", listOf(id))
    }
}

/** The reads of the study timer and its reports over a workspace database. */
internal class SqlTimeReads(private val database: WorkspaceDatabase, private val lock: Mutex) : TimeReads {
    override suspend fun materialSeconds(day: String, materialId: Int, excludingId: Long?): Int = lock.withLock {
        database.studySessionQueries.materialSeconds(day, materialId.toLong(), excludingId)
            .executeAsOne().toInt()
    }

    override suspend fun daySeconds(day: String, excludingId: Long?): Map<String, Int> = lock.withLock {
        database.studySessionQueries.daySeconds(day, excludingId) { source, total -> source to total.toInt() }
            .executeAsList().toMap()
    }

    override suspend fun topicExists(id: Int): Boolean =
        lock.withLock { database.studySessionQueries.topicExists(id.toLong()).executeAsOne() > 0 }

    override suspend fun topicOfItem(itemId: Int): Int? = lock.withLock {
        database.studySessionQueries.topicOfItem(itemId.toLong()).executeAsOneOrNull()?.topic_id?.toInt()
    }

    override suspend fun materialExists(id: Int): Boolean =
        lock.withLock { database.studySessionQueries.materialExists(id.toLong()).executeAsOne() > 0 }

    override suspend fun sessionStart(id: Int): String? =
        lock.withLock { database.studySessionQueries.startOf(id.toLong()).executeAsOneOrNull() }

    override suspend fun sessions(limit: Int): List<SessionRow> = lock.withLock {
        database.studySessionQueries.latest(limit.toLong()) {
                id,
                started,
                ended,
                seconds,
                source,
                day,
                topic,
                material,
            ->
            SessionRow(id.toInt(), started, ended, seconds.toInt(), source, day, topic, material)
        }.executeAsList()
    }

    override suspend fun secondsPerDay(firstDay: String): List<DayTotal> = lock.withLock {
        database.studySessionQueries.perDay(firstDay) { day, source, total ->
            DayTotal(day, source, total.toInt())
        }
            .executeAsList()
    }

    override suspend fun secondsByTopic(firstDay: String): List<TopicTotal> = lock.withLock {
        database.studySessionQueries.byTopic(firstDay) { id, name, total ->
            TopicTotal(id?.toInt(), name, total.toInt())
        }
            .executeAsList()
    }

    override suspend fun secondsByMaterial(firstDay: String): List<MaterialTotal> = lock.withLock {
        database.studySessionQueries.byMaterial(firstDay) { id, title, total ->
            MaterialTotal(
                id.toInt(),
                title,
                total.toInt(),
            )
        }
            .executeAsList()
    }
}

/** The reads the statistics are computed from, over a workspace database. */
internal class SqlStatsReads(private val database: WorkspaceDatabase, private val lock: Mutex) : StatsReads {
    private fun tally(total: Long, good: Number) = Tally(total.toInt(), good.toInt())

    override suspend fun topicFigures(): TopicFigures = lock.withLock {
        val q = database.statsQueries
        TopicFigures(
            cards = q.cardTotalsByTopic { topic, total, good -> topic?.toInt() to tally(total, good) }
                .executeAsList().toMap(),
            questions = q.questionTotalsByTopic { topic, total, good -> topic?.toInt() to tally(total, good) }
                .executeAsList().toMap(),
            names = q.topicNames { id, name -> id.toInt() to name }.executeAsList().toMap(),
            withItems = q.topicsWithApprovedItems().executeAsList().map { it.topic_id?.toInt() }.toSet(),
            sizes = q.approvedSizes { topic, kind, total -> Triple(topic?.toInt(), kind, total.toInt()) }
                .executeAsList()
                .groupBy({ it.first }, { it.second to it.third })
                .mapValues { (_, rows) ->
                    (rows.firstOrNull { it.first == "card" }?.second ?: 0) to
                        (rows.firstOrNull { it.first == "question" }?.second ?: 0)
                },
        )
    }

    override suspend fun materialFigures(dueAt: String): MaterialFigures = lock.withLock {
        val q = database.statsQueries
        MaterialFigures(
            materials = q.materialList { id, title -> id.toInt() to title }.executeAsList(),
            items = q.materialItems { id, kind, status, material ->
                MaterialItem(id.toInt(), kind, status, checkNotNull(material).toInt())
            }
                .executeAsList(),
            cardEvents = q.cardEvents { item, total, good ->
                item.toInt() to tally(total, good)
            }.executeAsList().toMap(),
            questionEvents = q.questionEvents { item, total, good -> item.toInt() to tally(total, good) }
                .executeAsList().toMap(),
            dueCards = q.dueCards(dueAt).executeAsList().map { it.toInt() }.toSet(),
        )
    }

    override suspend fun reviewedCards(firstDay: String): List<ReviewedCard> = lock.withLock {
        database.statsQueries.reviewedCards(firstDay) { day, rating, previous ->
            ReviewedCard(day, rating.toInt(), previous)
        }
            .executeAsList()
    }

    override suspend fun confidenceTallies(firstDay: String): List<ConfidenceTally> = lock.withLock {
        database.statsQueries.confidenceTallies(firstDay) { level, answers, correct ->
            ConfidenceTally(level.toInt(), answers.toInt(), correct.toInt())
        }.executeAsList()
    }

    override suspend fun confidentWrong(firstDay: String, limit: Int): List<ConfidentWrong> = lock.withLock {
        database.statsQueries.confidentWrong(firstDay, limit.toLong()) { topic, name, wrong ->
            ConfidentWrong(topic!!.toInt(), name, wrong.toInt())
        }.executeAsList()
    }

    override suspend fun perDay(firstDay: String): PerDay = lock.withLock {
        val q = database.statsQueries
        PerDay(
            reviews = q.reviewsPerDay(firstDay) { day, total -> day to total.toInt() }.executeAsList().toMap(),
            attempts = q.attemptsPerDay(firstDay) { day, total -> day to total.toInt() }.executeAsList().toMap(),
        )
    }

    override suspend fun dueCardTimes(cutoff: String): List<String> = lock.withLock {
        database.statsQueries.dueCardTimes(cutoff).executeAsList()
    }

    override suspend fun answersByDay(firstDay: String): List<DayAnswers> = lock.withLock {
        val q = database.statsQueries
        val cards = q.cardAnswersByDay(firstDay) { day, topic, total, good ->
            DayAnswers(day, topic, false, total.toInt(), good.toInt())
        }.executeAsList()
        cards + q.questionAnswersByDay(firstDay) { day, topic, total, good ->
            DayAnswers(day, topic, true, total.toInt(), good.toInt())
        }.executeAsList()
    }

    override suspend fun summaryCounts(today: String): SummaryCounts = lock.withLock {
        SummaryCounts(
            reviewedToday = database.queueQueries.reviewedOn(today).executeAsOne().toInt(),
            answeredToday = database.statsQueries.attemptsOn(today).executeAsOne().toInt(),
            totalReviews = database.statsQueries.countReviews().executeAsOne().toInt(),
            totalAttempts = database.statsQueries.countAttempts().executeAsOne().toInt(),
            activeDays = database.statsQueries.activeDays().executeAsList().toSet(),
        )
    }
}

/**
 * `workspace.db` over a SQLDelight driver. One connection is shared by every call, so each call takes the
 * [lock]: statements of two coroutines never interleave on it.
 */
class SqlWorkspaceStore(private val driver: SqlDriver, private val lock: Mutex = Mutex()) :
    WorkspaceStore,
    StudyReads by SqlStudyReads(WorkspaceDatabase(driver), lock),
    TimeReads by SqlTimeReads(WorkspaceDatabase(driver), lock),
    StatsReads by SqlStatsReads(WorkspaceDatabase(driver), lock),
    PracticeReads by SqlPracticeReads(WorkspaceDatabase(driver), lock),
    PretestReads by SqlPretestReads(WorkspaceDatabase(driver), lock),
    NotebookReads by SqlNotebookReads(WorkspaceDatabase(driver), lock),
    TopicReads by SqlTopicReads(WorkspaceDatabase(driver), lock),
    LibraryReads by SqlLibraryReads(driver, lock),
    ReviewReads by SqlReviewReads(driver, lock),
    AuthoringReads by SqlAuthoringReads(driver, lock),
    ImageReads by SqlImageReads(driver, lock),
    ImportReads by SqlImportReads(driver, lock),
    GenerationReads by SqlGenerationReads(driver, lock),
    ChatReads by SqlChatReads(driver, lock) {
    internal val database = WorkspaceDatabase(driver)

    override suspend fun appliedMigrations(): List<String> = lock.withLock { driver.appliedMigrationIds() }

    override suspend fun studyDays(): List<StudyDayRow> = lock.withLock {
        driver.rows(
            "SELECT day, source, material_id, SUM(seconds) FROM live_study_session " +
                "GROUP BY day, source, material_id ORDER BY day, source, material_id",
        ) {
            with(Columns(it)) {
                StudyDayRow(checkNotNull(text()), checkNotNull(text()), int(), checkNotNull(int()))
            }
        }
    }

    // A mark made by converting a database carries the stamp 0: when it was made is not known.
    override suspend fun readStamps(): Map<Int, Long> = lock.withLock {
        driver.rows(
            "SELECT m.id, c.stamp FROM live_material m JOIN meta p ON p.key = 'reader.read.' || m.uid " +
                "JOIN change c ON c.entity = 'meta' AND c.uid = p.key WHERE p.value = '1' AND c.stamp > 0",
        ) { with(Columns(it)) { checkNotNull(int()) to checkNotNull(long()) } }.toMap()
    }

    override suspend fun pageProgress(firstDay: String): List<PageProgressRow> = lock.withLock {
        driver.rows(
            "SELECT p.material_id, m.title, p.day, p.ranges FROM page_progress p " +
                "JOIN live_material m ON m.id = p.material_id WHERE p.day >= ? ORDER BY p.day, p.material_id, p.uid",
            listOf(firstDay),
        ) {
            with(Columns(it)) {
                PageProgressRow(checkNotNull(int()), checkNotNull(text()), checkNotNull(text()), checkNotNull(text()))
            }
        }
    }

    override suspend fun materialUid(materialId: Int): String? = lock.withLock {
        driver.rows("SELECT uid FROM live_material AS material WHERE id = ?", listOf(materialId)) {
            Columns(it).text()
        }.firstOrNull()
    }

    override suspend fun items(): List<ItemRow> =
        lock.withLock { database.itemQueries.catalog(::itemRow).executeAsList() }

    override suspend fun item(id: Int): ItemRow? =
        lock.withLock { database.itemQueries.catalogById(id.toLong(), ::itemRow).executeAsOneOrNull() }

    override suspend fun meta(): Map<String, String> =
        lock.withLock { database.metaQueries.selectAll { key, value -> key to value }.executeAsList().toMap() }

    override suspend fun cardState(itemId: Int): CardScheduleRow? = lock.withLock {
        database.cardStateQueries.selectByItem(itemId.toLong()) { id, fsrsJson, due, state, reps, lapses, _ ->
            CardScheduleRow(id.toInt(), fsrsJson, due, state.toInt(), reps.toInt(), lapses.toInt())
        }.executeAsOneOrNull()
    }

    override fun close() = driver.close()
}

/** The same store over a connection that may write; reading and writing share one lock. */
class SqlWritableWorkspaceStore private constructor(
    private val driver: SqlDriver,
    private val lock: Mutex,
    private val reader: SqlWorkspaceStore,
    private val writer: ChangeWriter?,
    private val keepCopy: (String) -> Unit,
    private val onWritten: () -> Unit,
) : WritableWorkspaceStore,
    ExchangingStore,
    WorkspaceStore by reader {
    /**
     * [writer] says who and when the changes of this connection are; without it they keep the identifier the database
     * has, and nothing can be exchanged. [keepCopy] is what keeps a copy before an exchange replaces something and
     * [onWritten] is told after each write that was committed.
     */
    constructor(
        driver: SqlDriver,
        lock: Mutex = Mutex(),
        writer: ChangeWriter? = null,
        keepCopy: (String) -> Unit = {},
        onWritten: () -> Unit = {},
    ) : this(driver, lock, SqlWorkspaceStore(driver, lock), writer, keepCopy, onWritten)

    internal val database: WorkspaceDatabase get() = reader.database

    override suspend fun <T> write(block: WorkspaceWriter.() -> T): T = lock.withLock {
        reader.database.transactionWithResult {
            writer?.let { driver.run("UPDATE writer SET device = ?, now_ms = ?", listOf(it.device, it.nowMs())) }
            SqlWorkspaceWriter(reader.database, driver).block()
        }.also { onWritten() }
    }

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T = lock.withLock {
        val who = checkNotNull(writer) { "an exchange needs to know who writes" }
        block(RowExchange(driver, WORKSPACE_RULES, who, keepCopy))
    }

    override fun close() = driver.close()
}

/** Who writes the changes of a workspace, and the clock they are stamped with. */
class ChangeWriter(val device: String, val nowMs: () -> Long)

private class SqlPageProgressWriter(private val driver: SqlDriver) : PageProgressWriter {
    override fun addPages(materialId: Int, day: String, pages: IntRange) {
        val uid = driver.rows(
            "SELECT m.uid || ':' || ? || ':' || w.device FROM live_material m, writer w WHERE m.id = ?",
            listOf(day, materialId),
        ) { Columns(it).text() }.firstOrNull() ?: return
        val before = driver.rows("SELECT ranges FROM page_progress WHERE uid = ?", listOf(uid)) { Columns(it).text() }
            .firstOrNull()
        val after = (PageRanges.parse(before.orEmpty()) + pages).toString()
        if (after == before) return
        driver.run(
            "INSERT INTO page_progress (uid, material_id, day, ranges) VALUES (?, ?, ?, ?) " +
                "ON CONFLICT (uid) DO UPDATE SET ranges = excluded.ranges",
            listOf(uid, materialId, day, after),
        )
    }
}

private class SqlWorkspaceWriter(private val database: WorkspaceDatabase, private val driver: SqlDriver) :
    WorkspaceWriter,
    LibraryWriter by SqlLibraryWriter(driver),
    PageProgressWriter by SqlPageProgressWriter(driver),
    ReviewWriter by SqlReviewWriter(driver),
    AuthoringWriter by SqlAuthoringWriter(driver),
    ImageWriter by SqlImageWriter(driver),
    MaterialImportWriter by SqlMaterialImportWriter(driver),
    AnalysisWriter by SqlAnalysisWriter(driver),
    GenerationWriter by SqlGenerationWriter(driver),
    ChatWriter by SqlChatWriter(driver),
    AttemptWriter by SqlAttemptWriter(database),
    PretestWriter by SqlPretestWriter(database),
    NotebookWriter by SqlNotebookWriter(database),
    TopicWriter by SqlTopicWriter(database, driver) {
    override fun saveCardState(row: CardScheduleRow, updatedAt: String) {
        // The row is changed in place: a replace would remove it first.
        driver.run(
            "INSERT INTO card_state (item_id, fsrs_json, due, state, reps, lapses, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (item_id) DO UPDATE SET fsrs_json = excluded.fsrs_json, " +
                "due = excluded.due, state = excluded.state, reps = excluded.reps, lapses = excluded.lapses, " +
                "updated_at = excluded.updated_at, deleted_at = NULL",
            listOf(row.itemId, row.fsrsJson, row.due, row.state, row.reps, row.lapses, updatedAt),
        )
    }

    // The reviews made before the format said where count as made here.
    override fun lastReview(): ReviewLogRow? = driver.rows(
        "SELECT item_id, rating, reviewed_at, previous_state_json, duration_ms, day, id FROM live_review_log " +
            "WHERE device IS NULL OR device = (SELECT device FROM writer) ORDER BY reviewed_at DESC, id DESC LIMIT 1",
    ) {
        with(Columns(it)) {
            ReviewLogRow(
                checkNotNull(int()),
                checkNotNull(int()),
                checkNotNull(text()),
                text(),
                long(),
                checkNotNull(text()),
                long(),
            )
        }
    }.firstOrNull()

    override fun reviewedLater(review: ReviewLogRow): Boolean = driver.rows(
        "SELECT 1 FROM live_review_log WHERE item_id = ? AND reviewed_at > ?",
        listOf(review.itemId, review.reviewedAt),
    ) { true }.isNotEmpty()

    override fun restoreCardState(row: CardScheduleRow) {
        database.cardStateQueries.restore(
            row.fsrsJson,
            row.due,
            row.state.toLong(),
            row.reps.toLong(),
            row.lapses.toLong(),
            row.itemId.toLong(),
        )
    }

    override fun deleteCardState(itemId: Int) {
        driver.markDeleted("card_state", "item_id = ?", listOf(itemId))
    }

    override fun deleteReview(id: Long) {
        driver.markDeleted("review_log", "id = ?", listOf(id))
    }

    override fun saveMeta(key: String, value: String) {
        driver.run(
            "INSERT INTO meta (key, value) VALUES (?, ?) ON CONFLICT (key) DO UPDATE SET value = excluded.value",
            listOf(key, value),
        )
    }

    override fun insertSession(row: NewSession): Long {
        database.studySessionQueries.insert(
            row.startedAt,
            row.endedAt,
            row.seconds.toLong(),
            row.source,
            row.day,
            row.materialId?.toLong(),
            row.topicId?.toLong(),
        )
        return database.studySessionQueries.lastId().executeAsOne()
    }

    override fun updateSession(id: Long, endedAt: String, seconds: Int) {
        database.studySessionQueries.update(endedAt, seconds.toLong(), id)
    }

    override fun deleteSession(id: Long) {
        driver.markDeleted("study_session", "id = ?", listOf(id))
    }

    override fun addReview(entry: ReviewLogRow) {
        database.reviewLogQueries.insert(
            entry.itemId.toLong(),
            entry.rating.toLong(),
            entry.reviewedAt,
            entry.previousStateJson,
            entry.durationMs,
            entry.day,
        )
    }
}

/** The writes of the practice over a workspace database. */
private class SqlAttemptWriter(private val database: WorkspaceDatabase) : AttemptWriter {
    override fun insertAttempt(row: NewAttempt): Long {
        database.attemptQueries.insert(
            row.itemId.toLong(),
            row.answer,
            if (row.correct) 1L else 0L,
            row.seconds,
            row.answeredAt,
            row.day,
            row.confidence?.toLong(),
            row.releaseAt,
            row.seenAt,
        )
        return database.attemptQueries.lastId().executeAsOne()
    }

    override fun releaseAttempts(ids: List<Int>, at: String) {
        database.attemptQueries.releaseByIds(at, ids.map { it.toLong() })
    }

    override fun markSeen(ids: List<Int>, at: String) {
        database.attemptQueries.seenByIds(at, ids.map { it.toLong() })
    }

    override fun markSeenNow(ids: List<Int>, at: String) {
        database.attemptQueries.seenNowByIds(at, ids.map { it.toLong() })
    }

    override fun releaseAbandoned(at: String): Int {
        database.attemptQueries.releaseAbandoned(at)
        return database.attemptQueries.changes().executeAsOne().toInt()
    }
}

/** The writes of the pre-test over a workspace database. */
private class SqlPretestWriter(private val database: WorkspaceDatabase) : PretestWriter {
    override fun insertPretestAttempt(row: NewPretestAttempt) {
        database.pretestAttemptQueries.insert(
            row.itemId.toLong(),
            row.roundId,
            row.answer,
            if (row.correct) 1L else 0L,
            row.confidence?.toLong(),
            row.seconds,
            row.answeredAt,
            row.day,
        )
    }
}

/** The writes of the error notebook over a workspace database. */
private class SqlNotebookWriter(private val database: WorkspaceDatabase) : NotebookWriter {
    override fun insertNotebookRun(materialId: Int?, at: String): Int {
        database.notebookQueries.insertRun(materialId?.toLong(), at, at)
        return database.notebookQueries.lastId().executeAsOne().toInt()
    }

    override fun insertErrorCard(card: NewErrorCard): Int {
        database.notebookQueries.insertCard(
            card.runId.toLong(),
            card.subtype,
            card.payloadJson,
            card.topicId?.toLong(),
            card.chunkId?.toLong(),
            card.sourceTitle,
            card.sourcePage?.toLong(),
            card.quote,
            card.originItemId.toLong(),
            card.createdAt,
            card.createdAt,
        )
        return database.notebookQueries.lastId().executeAsOne().toInt()
    }
}
