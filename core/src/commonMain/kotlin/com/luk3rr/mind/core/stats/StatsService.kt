/*
 * Filename: StatsService.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.stats

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.ActivityDay
import com.luk3rr.mind.core.contract.Calibration
import com.luk3rr.mind.core.contract.CalibrationFlag
import com.luk3rr.mind.core.contract.CalibrationLevel
import com.luk3rr.mind.core.contract.CalibrationTopic
import com.luk3rr.mind.core.contract.MaterialFocus
import com.luk3rr.mind.core.contract.MaterialStat
import com.luk3rr.mind.core.contract.Retention
import com.luk3rr.mind.core.contract.RetentionDay
import com.luk3rr.mind.core.contract.StatsOverview
import com.luk3rr.mind.core.contract.StatsSummary
import com.luk3rr.mind.core.contract.TopicStat
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.MaterialFigures
import com.luk3rr.mind.core.store.Tally
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.study.CardState
import com.luk3rr.mind.core.study.StudySettingsRules
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The fewest events a group needs before its accuracy counts as more than a first impression. */
internal const val MIN_EVENTS = 5

/** Below this accuracy a topic or a material counts as weak. */
internal const val WEAK_ACCURACY = 0.7
private const val WEAK_BONUS = 20.0
private const val UNSEEN_WEIGHT = 0.5
private const val REVIEW_WEIGHT = 0.25
private const val PASS_RATING = 2
private const val DEFAULT_DAYS = 30
private const val WEAKEST_LIMIT = 5
private const val MIN_CALIBRATION_ANSWERS = 5
private const val DAY_MS = 86_400_000L
private const val LEVEL_GUESS = 1
private const val LEVEL_CERTAIN = 3
private val OVERCONFIDENCE_BELOW = mapOf(1 to null, 2 to 0.6, 3 to 0.8)

/** `part / whole`, or `null` while there is nothing to divide by. */
private fun ratio(part: Int, whole: Int): Double? = if (whole == 0) null else part.toDouble() / whole

/** The day [days] days after (or before, when negative) a study day, both as ISO dates. */
internal fun addDays(isoDay: String, days: Int): String =
    Iso.format(Iso.parse("${isoDay}T00:00:00Z") + days * DAY_MS).substring(0, isoDay.length)

/** The current and the longest streak of consecutive study days with activity. */
internal fun streaks(days: Set<String>, today: String): Pair<Int, Int> {
    var longest = 0
    var run = 0
    var previous: String? = null
    for (day in days.sorted()) {
        run = if (previous != null && addDays(previous, 1) == day) run + 1 else 1
        longest = maxOf(longest, run)
        previous = day
    }
    // Today is not over yet, so it does not break the streak.
    var cursor = if (today in days) today else addDays(today, -1)
    var current = 0
    while (cursor in days) {
        current += 1
        cursor = addDays(cursor, -1)
    }
    return current to longest
}

/** Statistics over the study data: accuracy by topic and material, retention, activity, calibration and streaks. */
internal class StatsService(private val clock: Clock, private val tz: TzOffset) {
    private fun today() = StudyDay.of(clock(), tz)

    /** Accuracy per topic from card ratings and question answers (approved items only). */
    suspend fun topicStats(store: WorkspaceStore): List<TopicStat> {
        val figures = store.topicFigures()
        // Every topic of the workspace is listed, even one with nothing approved yet.
        val keys = figures.cards.keys + figures.questions.keys + figures.withItems + figures.names.keys
        return keys.map { key ->
            val cards = figures.cards[key] ?: Tally(0, 0)
            val questions = figures.questions[key] ?: Tally(0, 0)
            val events = cards.total + questions.total
            TopicStat(
                topicId = key,
                name = key?.let { figures.names[it] },
                cards = figures.sizes[key]?.first ?: 0,
                questions = figures.sizes[key]?.second ?: 0,
                cardReviews = cards.total,
                cardPasses = cards.good,
                questionAttempts = questions.total,
                questionCorrect = questions.good,
                events = events,
                accuracy = ratio(cards.good + questions.good, events),
                cardAccuracy = ratio(cards.good, cards.total),
                questionAccuracy = ratio(questions.good, questions.total),
                smallSample = events < MIN_EVENTS,
            )
        }.sortedWith { a, b ->
            when {
                (a.name == null) != (b.name == null) -> if (a.name == null) 1 else -1
                (a.name ?: "").lowercase() < (b.name ?: "").lowercase() -> -1
                else -> 1
            }
        }
    }

    /** Topics below the weak-accuracy line among those with enough events, lowest first. */
    private fun weakestTopics(topics: List<TopicStat>): List<TopicStat> = topics
        .filter { it.name != null && it.events >= MIN_EVENTS && (it.accuracy ?: 1.0) < WEAK_ACCURACY }
        .sortedWith { a, b ->
            val difference = (a.accuracy ?: 0.0) - (b.accuracy ?: 0.0)
            when {
                difference < 0 -> -1
                difference > 0 -> 1
                (a.name ?: "") < (b.name ?: "") -> -1
                else -> 1
            }
        }
        .take(WEAKEST_LIMIT)

    /** Share of reviews of mature cards (already in review) rated "Hard" or better. */
    suspend fun retention(store: WorkspaceStore, days: Int = DEFAULT_DAYS): Retention {
        val first = addDays(today(), -(days - 1))
        val totals = mutableMapOf<String, Tally>()
        for (log in store.reviewedCards(first)) {
            val state = Json.parseToJsonElement(log.previousStateJson).jsonObject["state"]?.jsonPrimitive?.intOrNull
            if (state != CardState.REVIEW) continue
            val before = totals[log.day] ?: Tally(0, 0)
            totals[log.day] = Tally(before.total + 1, before.good + if (log.rating >= PASS_RATING) 1 else 0)
        }
        val series =
            (0 until days).map { index ->
                val day = addDays(first, index)
                val tally = totals[day] ?: Tally(0, 0)
                RetentionDay(day, tally.total, tally.good, ratio(tally.good, tally.total))
            }
        val reviews = series.sumOf { it.reviews }
        return Retention(ratio(series.sumOf { it.passes }, reviews), reviews, series)
    }

    /** Confidence against accuracy over the practice answers of the last [days] study days. */
    suspend fun calibration(store: WorkspaceStore, days: Int = DEFAULT_DAYS): Calibration {
        val first = addDays(today(), -(days - 1))
        val rows = store.confidenceTallies(first)
        val levels =
            (LEVEL_GUESS..LEVEL_CERTAIN).map { level ->
                val row = rows.firstOrNull { it.level == level }
                val answers = row?.answers ?: 0
                val correct = row?.correct ?: 0
                val rate = ratio(correct, answers)
                val below = OVERCONFIDENCE_BELOW.getValue(level)
                val flagged =
                    below != null && rate != null && answers >= MIN_CALIBRATION_ANSWERS && rate < below
                CalibrationLevel(level, answers, correct, rate, if (flagged) CalibrationFlag.OVERCONFIDENT else null)
            }
        val topics = store.confidentWrong(first, WEAKEST_LIMIT).map { CalibrationTopic(it.topicId, it.name, it.count) }
        return Calibration(levels.any { it.answers > 0 }, levels, topics)
    }

    suspend fun activity(store: WorkspaceStore, days: Int = DEFAULT_DAYS): List<ActivityDay> {
        val first = addDays(today(), -(days - 1))
        val counts = store.perDay(first)
        return (0 until days).map { index ->
            val day = addDays(first, index)
            val reviews = counts.reviews[day] ?: 0
            val attempts = counts.attempts[day] ?: 0
            ActivityDay(day, reviews, attempts, reviews + attempts)
        }
    }

    suspend fun summary(store: WorkspaceStore): StatsSummary {
        val today = today()
        val counts = store.summaryCounts(today)
        val (current, longest) = streaks(counts.activeDays, today)
        val goal = StudySettingsRules.read(store).dailyGoal
        return StatsSummary(
            reviewedToday = counts.reviewedToday,
            answeredToday = counts.answeredToday,
            activityToday = counts.reviewedToday + counts.answeredToday,
            goal = goal,
            goalMet = counts.reviewedToday >= goal,
            currentStreak = current,
            longestStreak = longest,
            totalReviews = counts.totalReviews,
            totalAttempts = counts.totalAttempts,
        )
    }

    suspend fun overview(store: WorkspaceStore): StatsOverview {
        val summary = summary(store)
        // Both topic lists come from the same figures: reading them once spares a pass over every review.
        val topics = topicStats(store)
        return StatsOverview(
            summary = summary,
            topics = topics,
            weakest = weakestTopics(topics),
            retention = retention(store),
            activity = activity(store),
        )
    }

    /**
     * Per material: how many items it produced, where they stand (to review, approved, studied, unseen, due) and the
     * accuracy so far, plus a suggestion of which one to study now.
     */
    suspend fun materialStats(store: WorkspaceStore): List<MaterialStat> {
        val figures = store.materialFigures(Iso.format(clock()))
        val stats = figures.materials.map { (id, title) -> materialStat(figures, id, title) }
        val sorted =
            stats.sortedWith { a, b ->
                val difference = b.priority - a.priority
                when {
                    difference < 0 -> -1
                    difference > 0 -> 1
                    a.title.lowercase() < b.title.lowercase() -> -1
                    else -> 1
                }
            }
        return sorted.mapIndexed { index, stat ->
            if (index == 0 &&
                stat.priority > 0
            ) {
                stat.copy(suggested = true)
            } else {
                stat
            }
        }
    }

    private fun materialStat(figures: MaterialFigures, id: Int, title: String): MaterialStat {
        val all = figures.items.filter { it.materialId == id }
        val mine = all.filter { it.status != "discarded" }
        val approved = mine.filter { it.status == "approved" }
        var events = 0
        var good = 0
        var studied = 0
        var due = 0
        for (row in approved) {
            val tally = (if (row.kind == "card") figures.cardEvents else figures.questionEvents)[row.id] ?: Tally(0, 0)
            events += tally.total
            good += tally.good
            if (tally.total > 0) studied += 1
            if (row.kind == "card" && row.id in figures.dueCards) due += 1
        }
        val accuracy = ratio(good, events)
        val unseen = approved.size - studied
        val toReview = mine.count { it.status == "draft" }
        val weak = accuracy != null && events >= MIN_EVENTS && accuracy < WEAK_ACCURACY
        val parts =
            listOf(
                MaterialFocus.DUE to due.toDouble(),
                MaterialFocus.WEAK to if (weak) WEAK_BONUS + events * (WEAK_ACCURACY - accuracy) else 0.0,
                MaterialFocus.UNSEEN to unseen * UNSEEN_WEIGHT,
                MaterialFocus.REVIEW to if (approved.isEmpty()) toReview * REVIEW_WEIGHT else 0.0,
            )
        val priority = parts.fold(0.0) { sum, part -> sum + part.second }
        val top = parts.reduce { best, part -> if (part.second > best.second) part else best }
        return MaterialStat(
            materialId = id,
            title = title,
            created = mine.size,
            cards = mine.count { it.kind == "card" },
            questions = mine.count { it.kind == "question" },
            toReview = toReview,
            approved = approved.size,
            discarded = all.size - mine.size,
            studied = studied,
            unseen = unseen,
            due = due,
            events = events,
            accuracy = accuracy,
            smallSample = events < MIN_EVENTS,
            focus = if (priority > 0) top.first else null,
            priority = priority,
            suggested = false,
        )
    }
}
