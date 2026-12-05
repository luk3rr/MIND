-- Filename: 0010_sync_tombstones.sql
-- Created on: December 4, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- A synced row is never removed: deleting marks it with `deleted_at`, and the database refuses a removal. Only the
-- row asked for is marked. The app reads through the `live_*` views, which leave out what is marked, the chunks of a
-- marked material, and read as empty a link to something marked.

ALTER TABLE `material` ADD `deleted_at` text;
--> statement-breakpoint
ALTER TABLE `topic` ADD `deleted_at` text;
--> statement-breakpoint
ALTER TABLE `card_state` ADD `deleted_at` text;
--> statement-breakpoint
ALTER TABLE `review_log` ADD `deleted_at` text;
--> statement-breakpoint
ALTER TABLE `study_session` ADD `deleted_at` text;
--> statement-breakpoint
ALTER TABLE `chat_message` ADD `deleted_at` text;
--> statement-breakpoint
ALTER TABLE `image` ADD `deleted_at` text;
--> statement-breakpoint
DROP TRIGGER `material_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `material_sync_au` AFTER UPDATE OF `title`, `kind`, `filename`, `stored_path`, `status`, `page_count`, `char_count`, `ocr_confidence`, `error_code`, `error_detail`, `source_url`, `created_at`, `subject_user`, `subject_inferred`, `analyzed_at`, `deleted_at` ON `material` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material' AND uid = (SELECT uid FROM material WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material', (SELECT uid FROM material WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `topic_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `topic_sync_au` AFTER UPDATE OF `name`, `deleted_at` ON `topic` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'topic' AND uid = (SELECT uid FROM topic WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'topic', (SELECT uid FROM topic WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `card_state_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `card_state_sync_au` AFTER UPDATE OF `item_id`, `fsrs_json`, `due`, `state`, `reps`, `lapses`, `updated_at`, `deleted_at` ON `card_state` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'card_state' AND uid = (SELECT uid FROM item WHERE id = new.item_id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'card_state', (SELECT uid FROM item WHERE id = new.item_id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `review_log_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `review_log_sync_au` AFTER UPDATE OF `item_id`, `rating`, `reviewed_at`, `previous_state_json`, `duration_ms`, `day`, `deleted_at` ON `review_log` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'review_log' AND uid = (SELECT uid FROM review_log WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'review_log', (SELECT uid FROM review_log WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `study_session_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `study_session_sync_au` AFTER UPDATE OF `started_at`, `ended_at`, `seconds`, `source`, `day`, `material_id`, `topic_id`, `deleted_at` ON `study_session` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'study_session' AND uid = (SELECT uid FROM study_session WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'study_session', (SELECT uid FROM study_session WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `chat_message_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `chat_message_sync_au` AFTER UPDATE OF `question`, `answer`, `supported`, `citations_json`, `model`, `cost_usd`, `created_at`, `deleted_at` ON `chat_message` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'chat_message' AND uid = (SELECT uid FROM chat_message WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'chat_message', (SELECT uid FROM chat_message WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `image_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `image_sync_au` AFTER UPDATE OF `hash`, `ext`, `mime`, `bytes`, `width`, `height`, `animated`, `created_at`, `deleted_at` ON `image` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'image' AND uid = new.hash;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'image', new.hash, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP INDEX `topic_name_unique`;
--> statement-breakpoint
-- A name is taken only by a topic that is still there.
CREATE UNIQUE INDEX `topic_name_unique` ON `topic` (`name`) WHERE `deleted_at` IS NULL;
--> statement-breakpoint
CREATE TRIGGER `material_bd` BEFORE DELETE ON `material` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `chunk_bd` BEFORE DELETE ON `chunk` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `generation_run_bd` BEFORE DELETE ON `generation_run` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `item_bd` BEFORE DELETE ON `item` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `topic_bd` BEFORE DELETE ON `topic` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `card_state_bd` BEFORE DELETE ON `card_state` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `review_log_bd` BEFORE DELETE ON `review_log` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `attempt_bd` BEFORE DELETE ON `attempt` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `pretest_attempt_bd` BEFORE DELETE ON `pretest_attempt` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `study_session_bd` BEFORE DELETE ON `study_session` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `chat_message_bd` BEFORE DELETE ON `chat_message` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `image_bd` BEFORE DELETE ON `image` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `meta_bd` BEFORE DELETE ON `meta`
WHEN old.key IN ('new_per_day', 'daily_goal', 'desired_retention', 'maximum_interval', 'learning_steps', 'relearning_steps',
	'enable_fuzz', 'practice.feedback', 'practice.confidence', 'study.interleave', 'time.dailyGoalMin') OR old.key LIKE 'reader.lastPage.%' BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE VIEW `live_material` AS SELECT * FROM material WHERE deleted_at IS NULL;
--> statement-breakpoint
CREATE VIEW `live_topic` AS SELECT * FROM topic WHERE deleted_at IS NULL;
--> statement-breakpoint
CREATE VIEW `live_card_state` AS SELECT * FROM card_state WHERE deleted_at IS NULL;
--> statement-breakpoint
CREATE VIEW `live_review_log` AS SELECT * FROM review_log WHERE deleted_at IS NULL;
--> statement-breakpoint
CREATE VIEW `live_chat_message` AS SELECT * FROM chat_message WHERE deleted_at IS NULL;
--> statement-breakpoint
CREATE VIEW `live_image` AS SELECT * FROM image WHERE deleted_at IS NULL;
--> statement-breakpoint
CREATE VIEW `live_chunk` AS SELECT * FROM chunk
	WHERE EXISTS (SELECT 1 FROM material m WHERE m.id = chunk.material_id AND m.deleted_at IS NULL);
--> statement-breakpoint
CREATE VIEW `live_item` AS SELECT
	item.id,
	item.run_id,
	item.kind,
	item.subtype,
	item.payload_json,
	item.payload_version,
	item.status,
	CASE WHEN EXISTS (SELECT 1 FROM topic t WHERE t.id = item.topic_id AND t.deleted_at IS NULL)
		THEN item.topic_id END AS topic_id,
	CASE WHEN EXISTS (SELECT 1 FROM chunk c INNER JOIN material m ON m.id = c.material_id
		WHERE c.id = item.chunk_id AND m.deleted_at IS NULL) THEN item.chunk_id END AS chunk_id,
	item.source_title,
	item.source_page,
	item.quote,
	item.edited,
	item.origin,
	item.origin_item_id,
	item.created_at,
	item.approved_at,
	item.uid
	FROM item;
--> statement-breakpoint
CREATE VIEW `live_generation_run` AS SELECT
	generation_run.id,
	generation_run.kind,
	generation_run.subtype,
	CASE WHEN EXISTS (SELECT 1 FROM material m WHERE m.id = generation_run.material_id AND m.deleted_at IS NULL)
		THEN generation_run.material_id END AS material_id,
	generation_run.page_from,
	generation_run.page_to,
	CASE WHEN EXISTS (SELECT 1 FROM topic t WHERE t.id = generation_run.topic_id AND t.deleted_at IS NULL)
		THEN generation_run.topic_id END AS topic_id,
	generation_run.model,
	generation_run.requested,
	generation_run.generated,
	generation_run.discarded_no_source,
	generation_run.discarded_invalid,
	generation_run.discarded_duplicate,
	generation_run.discarded_unsupported,
	generation_run.approved,
	generation_run.approved_unedited,
	generation_run.discarded_review,
	generation_run.cost_usd,
	generation_run.status,
	generation_run.discard_log,
	generation_run.error_code,
	generation_run.error_detail,
	generation_run.job_id,
	generation_run.created_at,
	generation_run.finished_at,
	generation_run.discarded_out_of_scope,
	generation_run.rounds,
	generation_run.with_analysis,
	generation_run.uid
	FROM generation_run;
--> statement-breakpoint
CREATE VIEW `live_study_session` AS SELECT
	study_session.id,
	study_session.started_at,
	study_session.ended_at,
	study_session.seconds,
	study_session.source,
	study_session.day,
	CASE WHEN EXISTS (SELECT 1 FROM material m WHERE m.id = study_session.material_id AND m.deleted_at IS NULL)
		THEN study_session.material_id END AS material_id,
	CASE WHEN EXISTS (SELECT 1 FROM topic t WHERE t.id = study_session.topic_id AND t.deleted_at IS NULL)
		THEN study_session.topic_id END AS topic_id,
	study_session.uid,
	study_session.deleted_at
	FROM study_session
	WHERE study_session.deleted_at IS NULL;
