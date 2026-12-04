/*
 * Filename: RandomWork.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import kotlin.random.Random

private val TOPICS = listOf("Biologia", "Direito", "História", "Redes", "Química")
private const val CLOCK_MINUTES = 120

/** The rows that must exist at the end whatever the order of the exchanges: everything made and not taken back. */
internal class Ledger {
    val items = mutableSetOf<Any?>()
    val reviews = mutableSetOf<Any?>()
    private val seen = mutableSetOf<Any?>()

    /** Takes in what [db] holds that was never seen before; a copy of something taken back is not made again. */
    fun note(db: SQLiteConnection) {
        items.addAll(db.uids("item"))
        reviews.addAll(db.uids("review_log").filter { seen.add(it) })
    }
}

internal fun SQLiteConnection.uids(table: String): List<Any?> = rows("SELECT uid FROM $table").map { it["uid"] }

private fun SQLiteConnection.pick(random: Random, table: String): Any? =
    rows("SELECT id AS picked FROM $table ORDER BY id").randomOrNull(random)?.get("picked")

private fun SQLiteConnection.pickItem(random: Random): Int? = (pick(random, "item") as Long?)?.toInt()

private fun SQLiteConnection.undo(ledger: Ledger) {
    val last = value("SELECT uid FROM review_log ORDER BY id DESC LIMIT 1")
    undoLastReview()
    ledger.reviews -= last
}

private fun SQLiteConnection.ask(random: Random, text: String) {
    val chunk = pick(random, "chunk") ?: return
    val material = value("SELECT material_id FROM chunk WHERE id = ?", chunk)
    run(
        "INSERT INTO chat_message (question, answer, supported, citations_json, created_at) VALUES (?, 'r', 1, ?, ?)",
        text,
        """[{"chunkId":$chunk,"materialId":$material,"quote":"Texto"}]""",
        text,
    )
}

/** Moves the items of one topic into another and deletes it, as the app does. */
private fun SQLiteConnection.joinTopics(random: Random) {
    val from = pick(random, "topic") ?: return
    val into = pick(random, "topic")
    if (from == into) return
    run("UPDATE item SET topic_id = ? WHERE topic_id = ?", into, from)
    run("DELETE FROM topic WHERE id = ?", from)
}

private fun SQLiteConnection.touchLibrary(random: Random, text: String) {
    when (random.nextInt(LIBRARY_ACTIONS)) {
        0 -> pick(random, "material")?.let { run("DELETE FROM material WHERE id = ?", it) }
        1 -> pick(random, "material")?.let { run("UPDATE material SET title = ? WHERE id = ?", text, it) }
        2 -> pick(random, "study_session")?.let { run("DELETE FROM study_session WHERE id = ?", it) }
        3 -> ask(random, text)
        4 -> joinTopics(random)
        else -> if (random.nextInt(RARE) == 0) run("DELETE FROM chat_message")
    }
}

private fun SQLiteConnection.touchItems(random: Random, text: String, ledger: Ledger) {
    val item = pickItem(random) ?: return
    when (random.nextInt(ITEM_ACTIONS)) {
        0 -> rewrite(item, text)
        1 -> approve(item)
        2 -> discard(item)
        3 -> recover(item)
        4 -> undo(ledger)
        else -> review(item, text)
    }
}

private const val LIBRARY_ACTIONS = 6
private const val ITEM_ACTIONS = 8
private const val ACTIONS = 12
private const val RARE = 4

/** One thing a person does on this device, chosen by [random]; [text] tells it apart from every other. */
internal fun Replica.work(random: Random, text: String, ledger: Ledger) {
    when (random.nextInt(ACTIONS)) {
        0 -> db.study(text, TOPICS.random(random))

        1 -> db.generate(2)

        2 -> clockOff(random.nextInt(-CLOCK_MINUTES, CLOCK_MINUTES))

        3 -> db.losers().randomOrNull(random)?.let {
            if (db.restore(it) &&
                it.table == "review_log"
            ) {
                ledger.reviews += it.uid
            }
        }

        4, 5 -> db.touchLibrary(random, text)

        else -> db.touchItems(random, text, ledger)
    }
    ledger.note(db)
}
