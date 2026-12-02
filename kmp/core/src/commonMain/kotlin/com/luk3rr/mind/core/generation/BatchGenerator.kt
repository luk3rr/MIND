/*
 * Filename: generation/BatchGenerator.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.contract.DiscardNote
import com.luk3rr.mind.core.llm.CompleteOptions
import com.luk3rr.mind.core.llm.LlmProvider
import com.luk3rr.mind.core.llm.Message
import com.luk3rr.mind.core.review.text
import com.luk3rr.mind.core.store.NewDraft
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WorkspaceWriter
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.trimJs
import com.luk3rr.mind.core.topics.cleanTopic
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.yield

private const val LOG_LIMIT = 20
private const val NOTE_CHARS = 80

/** What became of the items of one batch. */
internal class BatchOutcome(var costUsd: Double = 0.0) {
    var accepted = 0
    var noSource = 0
    var invalid = 0
    var duplicate = 0
    var unsupported = 0
    var outOfScope = 0
    val log = mutableListOf<DiscardNote>()

    fun note(reason: String, text: String) {
        if (log.size < LOG_LIMIT) log += DiscardNote(reason, text.take(NOTE_CHARS))
    }

    fun repeated(text: String) {
        duplicate += 1
        note("duplicate", text)
    }

    private fun lostSource(reason: String, text: String) {
        noSource += 1
        note(reason, text)
    }

    fun withoutSource(chunk: SourceChunk?, text: String) =
        lostSource(if (chunk == null) "chunk_not_in_batch" else "source_is_context", text)

    fun badQuote(reason: String, text: String) = lostSource(reason, text)
}

/** An item the model proposed, before any check. */
internal class Proposal(
    /** What the person reads first: the front of a card or the statement of a question. */
    val title: String,
    /** Why it is malformed, or `null`. */
    val problem: String?,
    val source: SourceOut,
    val topic: String?,
    val subtype: String,
    val payload: () -> String,
    val card: CardOut? = null,
    val question: QuestionOut? = null,
)

/** A proposal with a verified source that is not a repetition. */
internal class Candidate(val proposal: Proposal, val chunk: SourceChunk)

/** The settings one batch is generated with. */
internal class BatchRequest(
    val runId: Int,
    val kind: String,
    val prompt: ItemPrompt,
    val model: String,
    val judgeModel: String,
    /** The topic every item of the run goes to, or `null` to use the labels of the model. */
    val topicId: Int?,
)

/**
 * Asks the model for the items of a batch, verifies their sources and has a second model review them; what passes is
 * stored as drafts by [store].
 */
internal class BatchGenerator(
    private val provider: LlmProvider,
    private val normalizer: TextNormalizer,
    private val normalize: (String) -> String,
    private val now: () -> String,
) {
    private val screening = Screening(normalize)
    private val reviewer = Reviewer(Judge(provider))

    private suspend fun ask(request: BatchRequest, topics: List<String>): Pair<List<Proposal>, Double> {
        val card = request.kind == "card"
        val base = if (card) buildCardMessages(request.prompt) else buildQuestionMessages(request.prompt)
        val messages = withKnownTopics(withSelfContained(base), topics)
        return if (card) cards(request, messages) else questions(request, messages)
    }

    private suspend fun cards(request: BatchRequest, messages: List<Message>): Pair<List<Proposal>, Double> {
        val options = CompleteOptions(request.model, purpose = "generation", schemaName = "CardBatch")
        val answer = provider.complete(messages, CARD_BATCH_SCHEMA, options, ::parseCardBatch)
        val proposals = answer.value.map { card ->
            Proposal(
                card.front,
                cardProblem(card, request.prompt.subtype, normalizer),
                card.source,
                card.topic,
                request.prompt.subtype,
                { cardPayload(card).toString() },
                card = card,
            )
        }
        return proposals to (answer.usage.costUsd ?: 0.0)
    }

    private suspend fun questions(request: BatchRequest, messages: List<Message>): Pair<List<Proposal>, Double> {
        val options = CompleteOptions(request.model, purpose = "generation", schemaName = "QuestionBatch")
        val answer = provider.complete(messages, QUESTION_BATCH_SCHEMA, options, ::parseQuestionBatch)
        val proposals = answer.value.map { question ->
            Proposal(
                question.statement,
                questionProblem(question, request.prompt.subtype, normalizer, normalize),
                question.source,
                question.topic,
                question.subtype,
                { questionPayload(question).toString() },
                question = question,
            )
        }
        return proposals to (answer.usage.costUsd ?: 0.0)
    }

    /** The candidates of one batch that passed every check, and the counts of what did not. */
    suspend fun propose(store: WorkspaceStore, request: BatchRequest): Pair<List<Candidate>, BatchOutcome> {
        val topics = if (request.topicId == null) store.topTopicNames(KNOWN_TOPICS_IN_PROMPT) else emptyList()
        // The batches in flight take turns between the steps, as their calls to a real provider make them do.
        yield()
        val (proposals, cost) = ask(request, topics)
        val outcome = BatchOutcome(cost)
        val found = screening.screen(request, proposals, screening.existing(store, request), outcome)
        yield()
        val kept = when {
            found.isEmpty() -> found
            request.kind == "card" -> reviewer.cards(request, found, outcome)
            else -> reviewer.questions(request, found, outcome)
        }
        return kept to outcome
    }

    /** Stores at most [remaining] of the candidates as drafts, checking again for repetitions. */
    suspend fun store(
        store: WritableWorkspaceStore,
        request: BatchRequest,
        candidates: List<Candidate>,
        outcome: BatchOutcome,
        remaining: Int,
    ) {
        val seen = screening.existing(store, request)
        val known = KnownTopics(store.allTopicNames(), normalizer)
        store.write {
            candidates.forEach { candidate ->
                if (outcome.accepted < remaining && screening.unseen(candidate.proposal, seen, outcome)) {
                    insert(request, candidate, topicOf(request, candidate, known))
                    outcome.accepted += 1
                }
            }
        }
    }

    private fun WorkspaceWriter.topicOf(request: BatchRequest, candidate: Candidate, known: KnownTopics): Int? =
        request.topicId ?: candidate.proposal.topic?.let(::cleanTopic)?.let { known.resolve(it, ::insertTopic) }

    private fun WorkspaceWriter.insert(request: BatchRequest, candidate: Candidate, topicId: Int?) {
        val proposal = candidate.proposal
        insertDraft(
            NewDraft(
                runId = request.runId,
                kind = request.kind,
                subtype = proposal.subtype,
                payloadJson = proposal.payload(),
                topicId = topicId,
                chunkId = candidate.chunk.id,
                sourceTitle = candidate.chunk.row.materialTitle,
                sourcePage = candidate.chunk.row.page,
                quote = trimJs(proposal.source.quote),
                createdAt = now(),
            ),
        )
    }
}
