/*
 * Filename: RandomWork.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.writableDriver
import kotlin.random.Random

private val NAMES = listOf("Algebra", "algebra", "Botany", "Cells", "Drama")
private val SETTINGS = listOf("new_per_day", "daily_goal", "study.interleave")
private const val AT = "'2026-03-09T00:00:00.000Z'"
private const val DAY = "'2026-03-09'"
private const val MINUTE = 60_000L
private const val MAX_SKEW = 120

/** What the actions draw from: the device they happen on and the rows it has. */
private class Draw(val replica: Replica, val random: Random) {
    fun pick(query: String): Long? = writableDriver(replica.database.path).use { driver ->
        val ids = driver.rows("$query ORDER BY 1") { checkNotNull(Columns(it).long()) }
        if (ids.isEmpty()) null else ids[random.nextInt(ids.size)]
    }

    fun item(where: String = "1") = pick("SELECT id FROM live_item WHERE $where")

    fun material() = pick("SELECT id FROM live_material")

    fun topic() = pick("SELECT id FROM live_topic")

    fun folder() = pick("SELECT id FROM live_material_folder")
}

/** Cards: drafted, decided, edited and studied. */
private class CardWork(private val draw: Draw) {
    val actions: List<() -> Unit> = listOf(
        ::draft,
        ::draft,
        { decide("status = 'approved', review_approval = 'unedited', approved_at = $AT") },
        { decide("status = 'discarded', review_discarded = 1") },
        ::edit,
        ::review,
        ::review,
        ::undo,
    )

    private fun draft() {
        val name = NAMES[draw.random.nextInt(NAMES.size)]
        val taken = draw.pick("SELECT id FROM live_topic WHERE lower(name) = lower('$name')")
        if (taken == null) draw.replica.sql("INSERT INTO topic (name) VALUES ('$name')")
        val topic = draw.pick("SELECT id FROM live_topic WHERE lower(name) = lower('$name')")
        val run = draw.pick("SELECT id FROM generation_run") ?: return
        val chunk = draw.pick("SELECT id FROM live_chunk")
        val origin = draw.item()
        draw.replica.sql(
            "INSERT INTO item (run_id, kind, subtype, payload_json, topic_id, chunk_id, origin_item_id, " +
                "created_at) VALUES ($run, 'card', 'basic', '{\"front\":\"${draw.random.nextInt()}\"}', $topic, " +
                "$chunk, $origin, $AT)",
        )
    }

    private fun decide(sets: String) {
        draw.item("status = 'draft'")?.let { draw.replica.sql("UPDATE item SET $sets WHERE id = $it") }
    }

    private fun edit() {
        val id = draw.item() ?: return
        val topic = draw.topic()
        draw.replica.sql(
            "UPDATE item SET payload_json = '{\"front\":\"${draw.random.nextInt()}\"}', edited = 1, " +
                "topic_id = $topic WHERE id = $id",
        )
    }

    private fun review() {
        val id = draw.item("status = 'approved'") ?: return
        draw.replica.sql(
            "INSERT INTO review_log (item_id, rating, reviewed_at, day) VALUES ($id, ${draw.random.nextInt(1, 5)}, " +
                "$AT, $DAY)",
            "INSERT INTO card_state (item_id, fsrs_json, due, reps, updated_at) VALUES ($id, '{}', $DAY, " +
                "${draw.random.nextInt(9)}, $AT) ON CONFLICT (item_id) DO UPDATE SET reps = excluded.reps, " +
                "deleted_at = NULL",
        )
    }

    private fun undo() {
        val id = draw.pick("SELECT id FROM live_review_log") ?: return
        draw.replica.sql(
            "UPDATE card_state SET deleted_at = $AT WHERE item_id = (SELECT item_id FROM review_log WHERE id = $id)",
            "UPDATE review_log SET deleted_at = $AT WHERE id = $id",
        )
    }
}

/** Topics: renamed, joined and deleted. */
private class TopicWork(private val draw: Draw) {
    val actions: List<() -> Unit> = listOf(
        ::renameTopic,
        ::joinTopics,
        ::deleteTopic,
    )

    private fun renameTopic() {
        val id = draw.topic() ?: return
        val name = NAMES[draw.random.nextInt(NAMES.size)]
        if (draw.pick("SELECT id FROM live_topic WHERE lower(name) = lower('$name') AND id != $id") == null) {
            draw.replica.sql("UPDATE topic SET name = '$name' WHERE id = $id")
        }
    }

    private fun joinTopics() {
        val source = draw.topic() ?: return
        val target = draw.pick("SELECT id FROM live_topic WHERE id != $source") ?: return
        draw.replica.sql(
            "UPDATE item SET topic_id = $target WHERE topic_id = $source",
            "UPDATE topic SET deleted_at = $AT, merged_into = (SELECT uid FROM topic WHERE id = $target) " +
                "WHERE id = $source",
        )
    }

    private fun deleteTopic() {
        draw.topic()?.let { draw.replica.sql("UPDATE topic SET deleted_at = $AT WHERE id = $it") }
    }
}

private val TAGS = listOf("exam", "Exam", "list", "summary", "site")

/** Folders of the materials, and where the materials are and what tags they carry. */
private class FolderWork(private val draw: Draw) {
    val actions: List<() -> Unit> = listOf(
        ::makeFolder,
        ::renameFolder,
        ::joinFolders,
        ::deleteFolder,
        ::move,
        ::move,
        ::tag,
        ::tag,
        ::untag,
    )

    private fun makeFolder() {
        val name = NAMES[draw.random.nextInt(NAMES.size)]
        if (draw.pick("SELECT id FROM live_material_folder WHERE lower(name) = lower('$name')") == null) {
            draw.replica.sql("INSERT INTO material_folder (name) VALUES ('$name')")
        }
    }

    private fun renameFolder() {
        val id = draw.folder() ?: return
        val name = NAMES[draw.random.nextInt(NAMES.size)]
        if (draw.pick("SELECT id FROM live_material_folder WHERE lower(name) = lower('$name') AND id != $id") == null) {
            draw.replica.sql("UPDATE material_folder SET name = '$name' WHERE id = $id")
        }
    }

    private fun joinFolders() {
        val source = draw.folder() ?: return
        val target = draw.pick("SELECT id FROM live_material_folder WHERE id != $source") ?: return
        draw.replica.sql(
            "UPDATE material SET folder_id = $target WHERE folder_id = $source",
            "UPDATE material_folder SET deleted_at = $AT, merged_into = " +
                "(SELECT uid FROM material_folder WHERE id = $target) WHERE id = $source",
        )
    }

    private fun deleteFolder() {
        val id = draw.folder() ?: return
        draw.replica.sql(
            "UPDATE material SET folder_id = NULL WHERE folder_id = $id",
            "UPDATE material_folder SET deleted_at = $AT WHERE id = $id",
        )
    }

    private fun move() {
        val material = draw.material() ?: return
        val folder = if (draw.random.nextInt(4) == 0) null else draw.folder()
        draw.replica.sql("UPDATE material SET folder_id = $folder WHERE id = $material")
    }

    private fun tag() {
        val material = draw.material() ?: return
        val title = TAGS[draw.random.nextInt(TAGS.size)]
        draw.replica.sql(
            "INSERT INTO material_tag (uid, material_id, title, created_at) VALUES ((SELECT uid FROM material " +
                "WHERE id = $material) || ':' || lower('$title'), $material, '$title', $AT) " +
                "ON CONFLICT (uid) DO UPDATE SET deleted_at = NULL, title = excluded.title",
        )
    }

    private fun untag() {
        draw.pick("SELECT id FROM live_material_tag")?.let {
            draw.replica.sql("UPDATE material_tag SET deleted_at = $AT WHERE id = $it")
        }
    }
}

/** Everything else: materials, timer, chat, settings and images. */
private class LibraryWork(private val draw: Draw) {
    val actions: List<() -> Unit> = listOf(
        { draw.replica.study("M${draw.random.nextInt(Int.MAX_VALUE)}") },
        ::renameMaterial,
        ::deleteMaterial,
        ::session,
        ::chat,
        ::settings,
        ::image,
        ::ink,
        ::ink,
        ::pages,
    )

    /** What a device read of a material on a day, written again as the person goes on. */
    private fun pages() {
        val material = draw.material() ?: return
        draw.replica.sql(
            "INSERT INTO page_progress (uid, material_id, day, ranges) VALUES " +
                "((SELECT uid FROM material WHERE id = $material) || ':' || $DAY || ':${draw.replica.device}', " +
                "$material, $DAY, '${draw.random.nextInt(1, 9)}') " +
                "ON CONFLICT (uid) DO UPDATE SET ranges = excluded.ranges",
        )
    }

    /** A drawing made, moved, erased or brought back by an undo. */
    private fun ink() {
        val material = draw.material() ?: return
        val existing = draw.pick("SELECT rowid FROM ink")
        when {
            existing == null || draw.random.nextBoolean() -> draw.replica.sql(
                "INSERT INTO ink (uid, material_id, page, data, created_at) VALUES " +
                    "('${draw.replica.device}-${draw.random.nextInt()}', $material, 1, 'drawn', $AT)",
            )

            draw.random.nextBoolean() ->
                draw.replica.sql("UPDATE ink SET data = 'moved ${draw.random.nextInt()}' WHERE rowid = $existing")

            else -> draw.replica.sql(
                "UPDATE ink SET deleted_at = CASE WHEN deleted_at IS NULL THEN $AT END WHERE rowid = $existing",
            )
        }
    }

    private fun renameMaterial() {
        val id = draw.material() ?: return
        draw.replica.sql("UPDATE material SET title = 'T${draw.random.nextInt()}' WHERE id = $id")
    }

    private fun deleteMaterial() {
        draw.material()?.let { draw.replica.sql("UPDATE material SET deleted_at = $AT WHERE id = $it") }
    }

    private fun session() {
        if (draw.random.nextBoolean()) {
            draw.replica.sql(
                "INSERT INTO study_session (started_at, ended_at, seconds, source, day, material_id, topic_id) " +
                    "VALUES ($AT, $AT, 60, 'review', $DAY, ${draw.material()}, ${draw.topic()})",
            )
        } else {
            draw.pick("SELECT id FROM live_study_session")?.let {
                draw.replica.sql("UPDATE study_session SET deleted_at = $AT WHERE id = $it")
            }
        }
    }

    private fun chat() {
        val chunk = draw.pick("SELECT id FROM live_chunk")
        if (chunk != null && draw.random.nextBoolean()) {
            draw.replica.sql(
                "INSERT INTO chat_message (question, answer, supported, citations_json, created_at) VALUES " +
                    "('q', 'a', 1, '[{\"chunkId\":$chunk,\"materialId\":' || (SELECT material_id FROM chunk " +
                    "WHERE id = $chunk) || '}]', $AT)",
            )
        } else {
            draw.replica.sql("UPDATE chat_message SET deleted_at = $AT WHERE deleted_at IS NULL")
        }
    }

    private fun settings() {
        val key = SETTINGS[draw.random.nextInt(SETTINGS.size)]
        draw.replica.sql(
            "INSERT INTO meta (key, value) VALUES ('$key', '${draw.random.nextInt(99)}') " +
                "ON CONFLICT (key) DO UPDATE SET value = excluded.value",
        )
    }

    private fun image() {
        val hash = "h${draw.random.nextInt(4)}"
        val deleted = if (draw.random.nextBoolean()) AT else "NULL"
        draw.replica.sql(
            "INSERT INTO image (hash, ext, mime, bytes, width, height, created_at, deleted_at) VALUES ('$hash', " +
                "'png', 'image/png', 1, 1, 1, $AT, $deleted) " +
                "ON CONFLICT (hash) DO UPDATE SET deleted_at = excluded.deleted_at",
        )
    }
}

/** What a person does on one device, drawn from [random]: every kind of write the app makes on synced rows. */
internal class RandomWork(private val replica: Replica, private val random: Random) {
    private val draw = Draw(replica, random)

    private val actions =
        CardWork(draw).actions + TopicWork(draw).actions + FolderWork(draw).actions + LibraryWork(draw).actions

    fun act() {
        if (random.nextInt(SKEW_ONE_IN) == 0) {
            replica.now += random.nextInt(-MAX_SKEW, MAX_SKEW) * MINUTE
        }
        actions[random.nextInt(actions.size)]()
    }

    private companion object {
        const val SKEW_ONE_IN = 25
    }
}
