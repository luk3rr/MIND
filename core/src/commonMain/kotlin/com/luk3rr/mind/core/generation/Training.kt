/*
 * Filename: generation/Training.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.library.matchQuery
import com.luk3rr.mind.core.review.parse
import com.luk3rr.mind.core.review.text
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.text.trimJs

private const val MAX_CHUNKS = 30
private const val MAX_AVOID = 25
private const val SEARCH_LIMIT = 20
private const val AVOID_CHARS = 160

/** The material to train a topic with: the source chunks and the first lines of the items it already has. */
internal class Training(val chunks: List<SourceChunk>, val avoid: List<String>)

private fun firstLine(payload: String): String {
    val data = parse(payload)
    val text = data.text(if ("front" in data) "front" else "statement")
    return trimJs(text).substringBefore('\n').take(AVOID_CHARS)
}

/** The source chunks of the items of the topic the person got wrong, the most failed first. */
private suspend fun failed(store: WorkspaceStore, topicId: Int): List<Int> = store.failedChunks(topicId)
    .groupBy { it.chunkId }
    .map { (id, rows) -> id to rows.sumOf { it.failures } }
    .sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { it.first })
    .map { it.first }

/** Failed source chunks first, then the best matches for the topic name, then the chunks of its own items. */
internal suspend fun training(store: WorkspaceStore, topicId: Int): Result<Training> {
    val name = store.allTopicNames().firstOrNull { it.id == topicId }?.name
        ?: return fail(ErrorCode.TOPIC_NOT_FOUND, "Não existe tópico com id $topicId.")
    val ordered = LinkedHashSet(failed(store, topicId))
    val avoid = store.topicPayloads(topicId, MAX_AVOID).map(::firstLine).filter { it.isNotEmpty() }
    matchQuery(name)?.let { match -> ordered += store.search(match, SEARCH_LIMIT).map { it.chunkId } }
    // A topic given by hand rarely has its name in the text: its own items still say where to look.
    ordered += store.topicChunkIds(topicId)
    val wanted = ordered.take(MAX_CHUNKS)
    val rows = store.sourceChunksById(wanted).associateBy { it.id }
    return Result.Ok(Training(wanted.mapNotNull { rows[it]?.let(::SourceChunk) }, avoid))
}
