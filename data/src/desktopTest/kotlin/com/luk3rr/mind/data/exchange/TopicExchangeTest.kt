/*
 * Filename: TopicExchangeTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val LIVE = "SELECT name FROM live_topic ORDER BY name"

private const val OF_CARDS = "SELECT i.payload_json || ' ' || coalesce(t.name, '-') FROM live_item i " +
    "LEFT JOIN topic t ON t.id = i.topic_id ORDER BY i.payload_json"

/** Topics made, renamed and joined apart on several devices. */
class TopicExchangeTest {
    private val root = Files.createTempDirectory("mind-topics").toFile()
    private val base = Replica(root, "base").also {
        it.study("One")
        it.study("Two")
    }
    private val pc = Replica(root, "pc", base.database)
    private val tablet = Replica(root, "tablet", base.database)
    private val phone = Replica(root, "phone", base.database)

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun assertSettled() {
        settle(pc, tablet, phone)
        assertEquals(pc.content(), tablet.content())
        assertEquals(pc.content(), phone.content())
        assertEquals(pc.texts(OF_CARDS), tablet.texts(OF_CARDS))
        assertEquals(pc.texts(OF_CARDS), phone.texts(OF_CARDS))
    }

    private fun Replica.cardInNewTopic(name: String, front: String) = sql(
        "INSERT INTO topic (name) VALUES ('$name')",
        "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, created_at) VALUES (1, 'card', " +
            "'basic', '$front', 'approved', (SELECT max(id) FROM topic), '2026-03-09T00:00:00.000Z')",
    )

    @Test
    fun topicsMadeApartWithOneNameBecomeOne() {
        pc.cardInNewTopic("Math", "a")
        tablet.cardInNewTopic("math", "b")
        phone.cardInNewTopic("MATH", "c")
        assertSettled()
        assertEquals(3, pc.texts(LIVE).size)
        val kept = pc.text("SELECT name FROM live_topic WHERE lower(name) = 'math'")
        assertEquals(listOf("a $kept", "b $kept", "c $kept"), pc.texts(OF_CARDS).take(3))
    }

    @Test
    fun renamingOntoTheNameOfAnotherJoinsThem() {
        pc.sql("UPDATE topic SET name = 'Shared' WHERE name = 'Topic One'")
        tablet.sql("UPDATE topic SET name = 'Shared' WHERE name = 'Topic Two'")
        assertSettled()
        assertEquals(listOf("Shared"), pc.texts(LIVE))
        assertEquals(2, pc.texts(OF_CARDS).count { it.endsWith("Shared") })
    }

    @Test
    fun namesExchangedBetweenTopicsDoNotJoinThem() {
        pc.sql(
            "UPDATE topic SET name = 'Aside' WHERE name = 'Topic One'",
            "UPDATE topic SET name = 'Topic One' WHERE name = 'Topic Two'",
            "UPDATE topic SET name = 'Topic Two' WHERE name = 'Aside'",
        )
        assertSettled()
        assertEquals(listOf("Topic One", "Topic Two"), tablet.texts(LIVE))
    }

    @Test
    fun whatArrivesForAJoinedTopicFollowsTheJoin() {
        tablet.sql(
            "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, created_at) VALUES (1, " +
                "'card', 'basic', 'late', 'approved', ${idOf("topic", "name", "Topic One")}, " +
                "'2026-03-09T00:00:00.000Z')",
        )
        pc.join("Topic One", "Topic Two")
        assertSettled()
        assertEquals("late Topic Two", pc.texts(OF_CARDS).first { it.startsWith("late") })
    }

    @Test
    fun topicsJoinedIntoEachOtherBecomeOne() {
        pc.join("Topic One", "Topic Two")
        tablet.join("Topic Two", "Topic One")
        assertSettled()
        assertEquals(1, pc.texts(LIVE).size)
        val kept = pc.texts(LIVE).single()
        assertEquals(2, pc.texts(OF_CARDS).count { it.endsWith(kept) })
    }

    @Test
    fun oneTopicJoinedIntoTwoOthersMakesTheThreeOne() {
        base.study("Three")
        val computers = listOf("pc3", "tablet3", "phone3").map { Replica(root, it, base.database) }
        val (one, other, third) = computers
        one.join("Topic One", "Topic Two")
        // The third device repoints to the first destination before it learns of the second one.
        third.pull(one)
        other.join("Topic One", "Topic Three")
        settle(one, other, third)
        assertEquals(1, one.texts(LIVE).size)
        computers.drop(1).forEach {
            assertEquals(one.content(), it.content())
            assertEquals(one.texts(OF_CARDS), it.texts(OF_CARDS))
        }
        val kept = one.texts(LIVE).single()
        assertEquals(3, one.texts(OF_CARDS).count { it.endsWith(kept) })
    }

    /** What "join topics" writes. */
    private fun Replica.join(source: String, target: String) = sql(
        "UPDATE item SET topic_id = ${idOf("topic", "name", target)} WHERE topic_id = " +
            idOf("topic", "name", source),
        "UPDATE topic SET deleted_at = '2026-03-09T00:00:00.000Z', merged_into = " +
            "(SELECT uid FROM topic WHERE name = '$target') WHERE name = '$source'",
    )
}
