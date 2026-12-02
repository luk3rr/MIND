/*
 * Filename: generation/Topics.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.generation

import com.luk3rr.mind.core.store.TopicName
import com.luk3rr.mind.core.workspaces.TextNormalizer

/** How many existing topic labels the model is shown. */
internal const val KNOWN_TOPICS_IN_PROMPT = 40

private val STOPWORDS = "a o as os e de da do das dos em no na para por com um uma".split(" ").toSet()
private val SEPARATOR = Regex("[^a-z0-9]+")
private const val PLURAL_LENGTH = 3

/**
 * The words of a topic label that carry its meaning: lower case, no accents or punctuation, no small connecting words
 * and with a plural "s" removed.
 */
internal fun topicWords(name: String, normalizer: TextNormalizer): List<String> =
    withoutAccents(name, normalizer).lowercase().split(SEPARATOR)
        .filter { it.isNotEmpty() && it !in STOPWORDS }
        .map { if (it.length > PLURAL_LENGTH && it.endsWith("s")) it.dropLast(1) else it }

/** Whether two sets of words differ by nothing, or by one extra word on a label of two words or more. */
private fun variants(first: Set<String>, second: Set<String>): Boolean {
    val (small, large) = if (first.size <= second.size) first to second else second to first
    val extra = large.size - small.size
    return large.containsAll(small) && (extra == 0 || (extra == 1 && small.size >= 2))
}

/** The topics of a workspace while a batch is stored, so a variant of a label reuses the topic it varies. */
internal class KnownTopics(topics: List<TopicName>, private val normalizer: TextNormalizer) {
    private val byName = LinkedHashMap<String, TopicName>().apply { topics.forEach { put(it.name.lowercase(), it) } }

    private fun similar(name: String): TopicName? {
        val wanted = topicWords(name, normalizer).toSet()
        if (wanted.isEmpty()) return null
        return byName.values.filter {
            val words = topicWords(it.name, normalizer).toSet()
            words.isNotEmpty() && variants(words, wanted)
        }.minByOrNull { it.id }
    }

    /** The id of the topic named [name] (or a close variant of it), created with [create] when there is none. */
    fun resolve(name: String, create: (String) -> Int): Int {
        val key = name.lowercase()
        val found = byName[key] ?: similar(name) ?: TopicName(create(name), name).also { byName[key] = it }
        return found.id
    }
}
