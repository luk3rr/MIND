/*
 * Filename: EntityRules.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

/** What a column holds, and therefore how it travels. */
internal sealed interface Kind {
    data object Text : Kind

    data object Whole : Kind

    data object Real : Kind

    /** A local number of a row of [entity]; it travels as the global identifier of that row. */
    data class Ref(val entity: String) : Kind

    /** The citations of a chat answer, whose chunks and materials are local numbers inside the JSON. */
    data object Citations : Kind

    /** Where a review was made; empty means "not said", which never counts as made on the device that reads it. */
    data object Origin : Kind
}

internal data class Column(val name: String, val kind: Kind)

/** How the rows of a table are told apart on every device. */
internal sealed interface Identity {
    /** A column of the row holds its global identifier. */
    data class Own(val column: String) : Identity

    /** The row belongs to a row of [entity], through [column], and goes by its identifier. */
    data class OfParent(val column: String, val entity: String) : Identity
}

/**
 * How the rows of one synced table are exchanged. [columns] are all that travel; [local] stay on each device.
 * With [deleteWins], a row marked as deleted stays deleted whatever is written to it elsewhere.
 */
internal data class EntityRules(
    val table: String,
    val identity: Identity,
    val columns: List<Column>,
    val local: List<String> = emptyList(),
    val deleteWins: Boolean = false,
    /** Whether a version that loses to a concurrent one is kept; not for what follows from the rest of the data. */
    val keepsLosers: Boolean = true,
    /** Which rows of the table travel, when not all do. */
    val onlyWhere: String? = null,
)

private fun text(vararg names: String) = names.map { Column(it, Kind.Text) }

private fun whole(vararg names: String) = names.map { Column(it, Kind.Whole) }

private fun real(vararg names: String) = names.map { Column(it, Kind.Real) }

private fun ref(name: String, entity: String) = listOf(Column(name, Kind.Ref(entity)))

private val OWN = Identity.Own("uid")

/** The settings that travel; the others, such as how this device counts time, stay where they are. */
private const val SYNCED_SETTINGS =
    "t.key IN ('new_per_day', 'daily_goal', 'desired_retention', 'maximum_interval', 'learning_steps', " +
        "'relearning_steps', 'enable_fuzz', 'practice.feedback', 'practice.confidence', 'study.interleave', " +
        "'time.dailyGoalMin', 'workspace.name', 'workspace.archivedAt') OR t.key LIKE 'reader.lastPage.%' " +
        "OR t.key LIKE 'reader.read.%'"

/** The synced tables of a workspace, each after the ones its rows point to. */
internal val WORKSPACE_RULES: List<EntityRules> = listOf(
    EntityRules("topic", OWN, text("name", "deleted_at", "merged_into"), listOf("id"), deleteWins = true),
    EntityRules("material_folder", OWN, text("name", "deleted_at", "merged_into"), listOf("id"), deleteWins = true),
    EntityRules(
        "material",
        OWN,
        text("title", "kind", "filename", "stored_path", "status") + whole("page_count", "char_count") +
            real("ocr_confidence") +
            text("error_code", "error_detail", "source_url", "created_at", "subject_user", "subject_inferred") +
            text("analyzed_at", "deleted_at") + ref("folder_id", "material_folder") + text("file_sha256") +
            whole("file_size"),
        listOf("id", "job_id", "analysis_job_id"),
        deleteWins = true,
    ),
    EntityRules(
        "material_tag",
        OWN,
        ref("material_id", "material") + text("title", "created_at", "deleted_at"),
        listOf("id"),
    ),
    EntityRules(
        "ink",
        OWN,
        ref("material_id", "material") + whole("page") + text("data", "created_at", "deleted_at"),
        keepsLosers = false,
    ),
    EntityRules(
        "chunk",
        OWN,
        ref("material_id", "material") + whole("ordinal", "page") + text("section", "text", "role") +
            whole("starts_unit", "unit"),
        listOf("id"),
    ),
    EntityRules(
        "generation_run",
        OWN,
        text("kind", "subtype") + ref("material_id", "material") + whole("page_from", "page_to") +
            ref("topic_id", "topic") + text("model") +
            whole("requested", "generated", "discarded_no_source", "discarded_invalid", "discarded_duplicate") +
            whole("discarded_unsupported", "discarded_out_of_scope", "rounds", "with_analysis", "approved") +
            whole("approved_unedited", "discarded_review") + real("cost_usd") +
            text("status", "discard_log", "error_code", "error_detail", "created_at", "finished_at"),
        listOf("id", "job_id"),
    ),
    EntityRules(
        "item",
        OWN,
        ref("run_id", "generation_run") + text("kind", "subtype", "payload_json") + whole("payload_version") +
            text("status") + ref("topic_id", "topic") + ref("chunk_id", "chunk") + text("source_title") +
            whole("source_page") + text("quote") + whole("edited") + text("origin") + ref("origin_item_id", "item") +
            text("created_at", "approved_at", "review_approval") + whole("review_discarded"),
        listOf("id"),
    ),
    EntityRules(
        "card_state",
        Identity.OfParent("item_id", "item"),
        text("fsrs_json", "due") + whole("state", "reps", "lapses") + text("updated_at", "deleted_at"),
        keepsLosers = false,
    ),
    EntityRules(
        "review_log",
        OWN,
        ref("item_id", "item") + whole("rating") + text("reviewed_at", "previous_state_json") +
            whole("duration_ms") + text("day", "deleted_at") + Column("device", Kind.Origin),
        listOf("id"),
        deleteWins = true,
    ),
    EntityRules(
        "attempt",
        OWN,
        ref("item_id", "item") + text("answer") + whole("correct") + real("seconds") +
            text("answered_at", "day") + whole("confidence") + text("release_at", "seen_at"),
        listOf("id"),
    ),
    EntityRules(
        "pretest_attempt",
        OWN,
        ref("item_id", "item") + text("round_id", "answer") + whole("correct", "confidence") + real("seconds") +
            text("answered_at", "day"),
        listOf("id"),
    ),
    EntityRules(
        "study_session",
        OWN,
        text("started_at", "ended_at") + whole("seconds") + text("source", "day") + ref("material_id", "material") +
            ref("topic_id", "topic") + text("deleted_at"),
        listOf("id"),
        deleteWins = true,
    ),
    EntityRules(
        "page_progress",
        OWN,
        ref("material_id", "material") + text("day", "ranges"),
        keepsLosers = false,
    ),
    EntityRules(
        "chat_message",
        OWN,
        text("question", "answer") + whole("supported") + Column("citations_json", Kind.Citations) + text("model") +
            real("cost_usd") + text("created_at", "deleted_at"),
        listOf("id"),
        deleteWins = true,
    ),
    EntityRules(
        "image",
        Identity.Own("hash"),
        text("ext", "mime") + whole("bytes", "width", "height", "animated") + text("created_at", "deleted_at"),
    ),
    EntityRules("meta", Identity.Own("key"), text("value"), onlyWhere = SYNCED_SETTINGS),
)

/**
 * The synced tables of the study planning. Its rows point to each other by global identifier and there are no foreign
 * keys, so they travel as they are.
 */
internal val PLANNING_RULES: List<EntityRules> = listOf(
    EntityRules(
        "subject",
        OWN,
        text("title", "rank", "workspace_uid", "seen_at", "completed_at", "created_at", "deleted_at", "prefix"),
        deleteWins = true,
    ),
    EntityRules(
        "lane",
        OWN,
        text("subject_uid", "title", "state", "rank", "created_at", "deleted_at"),
        deleteWins = true,
    ),
    EntityRules(
        "task",
        OWN,
        text("subject_uid", "lane_uid", "parent_uid", "title", "description", "due_date", "rank") +
            text("created_at", "deleted_at", "former_numbers") + whole("number"),
        deleteWins = true,
    ),
    EntityRules("marker", OWN, text("title", "rank", "created_at", "deleted_at"), deleteWins = true),
    EntityRules("task_marker", OWN, text("task_uid", "marker_uid", "created_at", "deleted_at")),
    EntityRules("task_tag", OWN, text("task_uid", "title", "created_at", "deleted_at")),
    EntityRules("queue", OWN, text("current_uid", "created_at", "deleted_at")),
    // Written once and never changed, each with an identifier of its own: two devices only ever add to it.
    EntityRules(
        "task_event",
        OWN,
        text("task_uid", "at", "kind", "origin", "client", "from_subject_uid", "from_lane_uid", "from_lane") +
            text("from_state", "to_subject_uid", "to_lane_uid", "to_lane", "to_state", "fields", "previous_uid") +
            text("deleted_at"),
        deleteWins = true,
        keepsLosers = false,
    ),
)

/**
 * The tables of `collections.db`. A collection stays deleted whatever is written to it elsewhere; two live ones of the
 * same name are joined into one, which `merged_into` says. A workspace in a collection follows the greater stamp, as a
 * tag of a task does.
 */
internal val COLLECTIONS_RULES: List<EntityRules> = listOf(
    EntityRules("collection", OWN, text("name", "created_at", "deleted_at", "merged_into"), deleteWins = true),
    EntityRules("collection_workspace", OWN, text("collection_uid", "workspace_uid", "created_at", "deleted_at")),
)

/**
 * The tables of `acervo.db`. A book that was taken out of the catalog stays out whatever is written to it elsewhere;
 * where the person is in a book, whether it was
 * read and which devices have its file follow the greater stamp. Nothing lost is kept:
 * none of it can be brought back on a screen.
 */
internal val ACERVO_RULES: List<EntityRules> = listOf(
    EntityRules(
        "book",
        OWN,
        text("rel_path", "format", "title", "content_hash", "created_at", "deleted_at", "custom_title") +
            whole("hidden") + text("author") + whole("size", "pages") + text("cover_hash", "cover_ext"),
        deleteWins = true,
        keepsLosers = false,
    ),
    EntityRules(
        "book_state",
        Identity.Own("book_uid"),
        whole("page") + real("zoom") + whole("continuous") + text("opened_at"),
        keepsLosers = false,
    ),
    EntityRules("book_read", Identity.Own("book_uid"), whole("read"), keepsLosers = false),
    EntityRules(
        "book_format",
        OWN,
        text("book_uid", "format") + whole("size") + text("content_hash", "file_name", "deleted_at"),
        keepsLosers = false,
    ),
    EntityRules(
        "book_position",
        OWN,
        text("book_uid", "format") + whole("chapter", "char_offset") + real("fraction"),
        keepsLosers = false,
    ),
    EntityRules(
        "book_ink",
        OWN,
        text("book_uid") + whole("page") + text("data", "created_at", "deleted_at"),
        keepsLosers = false,
    ),
    EntityRules(
        "book_session",
        OWN,
        text("book_uid", "started_at", "ended_at") + whole("seconds") + text("day", "deleted_at"),
        deleteWins = true,
        keepsLosers = false,
    ),
    EntityRules("book_progress", OWN, text("book_uid", "day", "ranges"), keepsLosers = false),
    EntityRules(
        "book_copy",
        OWN,
        text("book_uid", "device", "device_name", "created_at", "deleted_at", "format"),
        keepsLosers = false,
    ),
)
