/*
 * Filename: core/src/commonMain/kotlin/com/luk3rr/mind/core/topics/TopicService.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.topics

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.FieldError
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicList
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.listing.sortedByName
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.collapseSpaces

private const val MAX_TOPIC_CHARS = 80

private fun notFound(topicId: Int) = fail(ErrorCode.TOPIC_NOT_FOUND, "Não existe tópico com id $topicId.")

/** The name of a topic as the generation cleans it: spaces collapsed and at most 80 characters; `null` when empty. */
internal fun cleanTopic(raw: String): String? = collapseSpaces(raw).take(MAX_TOPIC_CHARS).ifEmpty { null }

/** Topic management: list, rename, merge and delete. */
internal class TopicService {
    suspend fun list(store: WorkspaceStore): TopicList = TopicList(
        store.topicList().sortedByName { it.name }.map { TopicInfo(it.id, it.name, it.cards, it.questions) },
    )

    private suspend fun get(store: WorkspaceStore, topicId: Int): Result<TopicInfo> =
        list(store).topics.firstOrNull { it.id == topicId }?.let { Result.Ok(it) } ?: notFound(topicId)

    suspend fun create(store: WritableWorkspaceStore, raw: String): Result<TopicInfo> {
        val name = cleanTopic(raw)
        val problem = when {
            name == null -> "Informe um nome."
            store.topicIdByLowerName(name.lowercase()) != null -> "Já existe um tópico com esse nome."
            else -> null
        }
        if (problem != null || name == null) {
            return fail(ErrorCode.VALIDATION_ERROR, problem.orEmpty(), listOf(FieldError("name", problem.orEmpty())))
        }
        var created = 0
        store.write { created = insertTopic(name) }
        return get(store, created)
    }

    suspend fun rename(store: WritableWorkspaceStore, topicId: Int, raw: String): Result<TopicInfo> {
        val name = cleanTopic(raw)
        return when {
            name == null ->
                fail(
                    ErrorCode.VALIDATION_ERROR,
                    "O nome do tópico não pode ser vazio.",
                    listOf(FieldError("name", "Informe um nome.")),
                )

            !store.topicExists(topicId) -> notFound(topicId)

            store.topicNameTaken(name.lowercase(), topicId) ->
                fail(
                    ErrorCode.VALIDATION_ERROR,
                    "Já existe um tópico com esse nome. Use a mesclagem para juntá-los.",
                    listOf(FieldError("name", "Nome já em uso.")),
                )

            else -> {
                store.write { renameTopic(topicId, name) }
                get(store, topicId)
            }
        }
    }

    /** Moves every item of [sourceId] to [targetId] and removes the source topic. */
    suspend fun merge(store: WritableWorkspaceStore, sourceId: Int, targetId: Int): Result<TopicInfo> = when {
        sourceId == targetId -> fail(ErrorCode.VALIDATION_ERROR, "Escolha dois tópicos diferentes para mesclar.")

        !store.topicExists(sourceId) -> notFound(sourceId)

        !store.topicExists(targetId) -> notFound(targetId)

        else -> {
            store.write { mergeTopics(sourceId, targetId) }
            get(store, targetId)
        }
    }

    /** Deletes a topic; its items stay, without a topic. */
    suspend fun delete(store: WritableWorkspaceStore, topicId: Int): Result<EmptyOutput> {
        if (!store.topicExists(topicId)) return notFound(topicId)
        store.write { deleteTopic(topicId) }
        return Result.Ok(EmptyOutput())
    }
}
