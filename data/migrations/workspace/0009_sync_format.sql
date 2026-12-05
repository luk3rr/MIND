-- Filename: 0009_sync_format.sql
-- Created on: December 4, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- Prepares the workspace for row by row synchronization between several devices: every synced row has a global
-- identifier and its last change is noted in `change` by triggers. Local numbers stay as the identity inside this
-- database. A row that already existed gets an identifier made from its number and a value of the row that never
-- changes, so two copies converted apart agree on it. The conversion itself is not a change.

-- Filling a column of a chunk must not rewrite its search index.
DROP TRIGGER `chunk_au`;
--> statement-breakpoint
CREATE TRIGGER `chunk_au` AFTER UPDATE OF `text` ON `chunk` BEGIN INSERT INTO chunk_fts(chunk_fts, rowid, text) VALUES ('delete', old.id, old.text); INSERT INTO chunk_fts(rowid, text) VALUES (new.id, new.text); END;
--> statement-breakpoint
ALTER TABLE `material` ADD `uid` text;
--> statement-breakpoint
UPDATE `material` SET `uid` = 'l' || id || ':' || created_at;
--> statement-breakpoint
CREATE UNIQUE INDEX `material_uid` ON `material` (`uid`);
--> statement-breakpoint
ALTER TABLE `chunk` ADD `uid` text;
--> statement-breakpoint
UPDATE `chunk` SET `uid` = 'l' || id || ':' || (SELECT m.created_at FROM material m WHERE m.id = chunk.material_id);
--> statement-breakpoint
CREATE UNIQUE INDEX `chunk_uid` ON `chunk` (`uid`);
--> statement-breakpoint
ALTER TABLE `generation_run` ADD `uid` text;
--> statement-breakpoint
UPDATE `generation_run` SET `uid` = 'l' || id || ':' || created_at;
--> statement-breakpoint
CREATE UNIQUE INDEX `generation_run_uid` ON `generation_run` (`uid`);
--> statement-breakpoint
ALTER TABLE `item` ADD `uid` text;
--> statement-breakpoint
UPDATE `item` SET `uid` = 'l' || id || ':' || created_at;
--> statement-breakpoint
CREATE UNIQUE INDEX `item_uid` ON `item` (`uid`);
--> statement-breakpoint
ALTER TABLE `topic` ADD `uid` text;
--> statement-breakpoint
UPDATE `topic` SET `uid` = 'l' || id || ':' || name;
--> statement-breakpoint
CREATE UNIQUE INDEX `topic_uid` ON `topic` (`uid`);
--> statement-breakpoint
ALTER TABLE `review_log` ADD `uid` text;
--> statement-breakpoint
UPDATE `review_log` SET `uid` = 'l' || id || ':' || reviewed_at;
--> statement-breakpoint
CREATE UNIQUE INDEX `review_log_uid` ON `review_log` (`uid`);
--> statement-breakpoint
ALTER TABLE `attempt` ADD `uid` text;
--> statement-breakpoint
UPDATE `attempt` SET `uid` = 'l' || id || ':' || answered_at;
--> statement-breakpoint
CREATE UNIQUE INDEX `attempt_uid` ON `attempt` (`uid`);
--> statement-breakpoint
ALTER TABLE `pretest_attempt` ADD `uid` text;
--> statement-breakpoint
UPDATE `pretest_attempt` SET `uid` = 'l' || id || ':' || answered_at;
--> statement-breakpoint
CREATE UNIQUE INDEX `pretest_attempt_uid` ON `pretest_attempt` (`uid`);
--> statement-breakpoint
ALTER TABLE `study_session` ADD `uid` text;
--> statement-breakpoint
UPDATE `study_session` SET `uid` = 'l' || id || ':' || started_at;
--> statement-breakpoint
CREATE UNIQUE INDEX `study_session_uid` ON `study_session` (`uid`);
--> statement-breakpoint
ALTER TABLE `chat_message` ADD `uid` text;
--> statement-breakpoint
UPDATE `chat_message` SET `uid` = 'l' || id || ':' || created_at;
--> statement-breakpoint
CREATE UNIQUE INDEX `chat_message_uid` ON `chat_message` (`uid`);
--> statement-breakpoint
-- The last page read hangs on the identifier of the material, not on its local number.
DELETE FROM `meta` WHERE `key` LIKE 'reader.lastPage.%'
	AND NOT EXISTS (SELECT 1 FROM `material` m WHERE 'reader.lastPage.' || m.id = `meta`.`key`);
--> statement-breakpoint
UPDATE `meta` SET `key` = 'reader.lastPage.' || (SELECT m.uid FROM `material` m WHERE 'reader.lastPage.' || m.id = `meta`.`key`)
	WHERE `key` LIKE 'reader.lastPage.%';
--> statement-breakpoint
CREATE INDEX `ix_item_run_status` ON `item` (`run_id`, `status`);
--> statement-breakpoint
CREATE INDEX `ix_review_log_item` ON `review_log` (`item_id`, `reviewed_at`);
--> statement-breakpoint
-- The last change of each synced row: `seq` orders the changes inside this device (a peer asks for what came after the
-- last one it saw), `stamp` and `device` say when and where the change was made.
CREATE TABLE `change` (
	`entity` text NOT NULL,
	`uid` text NOT NULL,
	`seq` integer NOT NULL,
	`stamp` integer NOT NULL,
	`device` text NOT NULL,
	PRIMARY KEY (`entity`, `uid`)
);
--> statement-breakpoint
CREATE UNIQUE INDEX `change_seq` ON `change` (`seq`);
--> statement-breakpoint
-- What this database writes changes with. The app sets `device` and `now_ms` in every writing transaction, so a copy
-- that came from another device writes as the device that holds it.
CREATE TABLE `writer` (
	`id` integer PRIMARY KEY NOT NULL CHECK (`id` = 1),
	`device` text NOT NULL,
	`now_ms` integer NOT NULL,
	`last_stamp` integer NOT NULL,
	`last_seq` integer NOT NULL
);
--> statement-breakpoint
INSERT INTO `writer` (`id`, `device`, `now_ms`, `last_stamp`, `last_seq`) VALUES (1, lower(hex(randomblob(16))), 0, 0, 0);
--> statement-breakpoint
CREATE TRIGGER `material_sync_ai` AFTER INSERT ON `material` BEGIN
	UPDATE material SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material' AND uid = (SELECT uid FROM material WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material', (SELECT uid FROM material WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `material_sync_au` AFTER UPDATE OF `title`, `kind`, `filename`, `stored_path`, `status`, `page_count`, `char_count`, `ocr_confidence`, `error_code`, `error_detail`, `source_url`, `created_at`, `subject_user`, `subject_inferred`, `analyzed_at` ON `material` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material' AND uid = (SELECT uid FROM material WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material', (SELECT uid FROM material WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `chunk_sync_ai` AFTER INSERT ON `chunk` BEGIN
	UPDATE chunk SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'chunk' AND uid = (SELECT uid FROM chunk WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'chunk', (SELECT uid FROM chunk WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `chunk_sync_au` AFTER UPDATE OF `material_id`, `ordinal`, `page`, `section`, `text`, `role`, `starts_unit`, `unit` ON `chunk` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'chunk' AND uid = (SELECT uid FROM chunk WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'chunk', (SELECT uid FROM chunk WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `generation_run_sync_ai` AFTER INSERT ON `generation_run` BEGIN
	UPDATE generation_run SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'generation_run' AND uid = (SELECT uid FROM generation_run WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'generation_run', (SELECT uid FROM generation_run WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `generation_run_sync_au` AFTER UPDATE OF `kind`, `subtype`, `material_id`, `page_from`, `page_to`, `topic_id`, `model`, `requested`, `generated`, `discarded_no_source`, `discarded_invalid`, `discarded_duplicate`, `discarded_unsupported`, `discarded_out_of_scope`, `rounds`, `with_analysis`, `approved`, `approved_unedited`, `discarded_review`, `cost_usd`, `status`, `discard_log`, `error_code`, `error_detail`, `created_at`, `finished_at` ON `generation_run` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'generation_run' AND uid = (SELECT uid FROM generation_run WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'generation_run', (SELECT uid FROM generation_run WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `item_sync_ai` AFTER INSERT ON `item` BEGIN
	UPDATE item SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'item' AND uid = (SELECT uid FROM item WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'item', (SELECT uid FROM item WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `item_sync_au` AFTER UPDATE OF `run_id`, `kind`, `subtype`, `payload_json`, `payload_version`, `status`, `topic_id`, `chunk_id`, `source_title`, `source_page`, `quote`, `edited`, `origin`, `origin_item_id`, `created_at`, `approved_at` ON `item` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'item' AND uid = (SELECT uid FROM item WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'item', (SELECT uid FROM item WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `topic_sync_ai` AFTER INSERT ON `topic` BEGIN
	UPDATE topic SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'topic' AND uid = (SELECT uid FROM topic WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'topic', (SELECT uid FROM topic WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `topic_sync_au` AFTER UPDATE OF `name` ON `topic` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'topic' AND uid = (SELECT uid FROM topic WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'topic', (SELECT uid FROM topic WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `review_log_sync_ai` AFTER INSERT ON `review_log` BEGIN
	UPDATE review_log SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'review_log' AND uid = (SELECT uid FROM review_log WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'review_log', (SELECT uid FROM review_log WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `review_log_sync_au` AFTER UPDATE OF `item_id`, `rating`, `reviewed_at`, `previous_state_json`, `duration_ms`, `day` ON `review_log` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'review_log' AND uid = (SELECT uid FROM review_log WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'review_log', (SELECT uid FROM review_log WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `attempt_sync_ai` AFTER INSERT ON `attempt` BEGIN
	UPDATE attempt SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'attempt' AND uid = (SELECT uid FROM attempt WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'attempt', (SELECT uid FROM attempt WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `attempt_sync_au` AFTER UPDATE OF `item_id`, `answer`, `correct`, `seconds`, `answered_at`, `day`, `confidence`, `release_at`, `seen_at` ON `attempt` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'attempt' AND uid = (SELECT uid FROM attempt WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'attempt', (SELECT uid FROM attempt WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `pretest_attempt_sync_ai` AFTER INSERT ON `pretest_attempt` BEGIN
	UPDATE pretest_attempt SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'pretest_attempt' AND uid = (SELECT uid FROM pretest_attempt WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'pretest_attempt', (SELECT uid FROM pretest_attempt WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `pretest_attempt_sync_au` AFTER UPDATE OF `item_id`, `round_id`, `answer`, `correct`, `confidence`, `seconds`, `answered_at`, `day` ON `pretest_attempt` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'pretest_attempt' AND uid = (SELECT uid FROM pretest_attempt WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'pretest_attempt', (SELECT uid FROM pretest_attempt WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `study_session_sync_ai` AFTER INSERT ON `study_session` BEGIN
	UPDATE study_session SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'study_session' AND uid = (SELECT uid FROM study_session WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'study_session', (SELECT uid FROM study_session WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `study_session_sync_au` AFTER UPDATE OF `started_at`, `ended_at`, `seconds`, `source`, `day`, `material_id`, `topic_id` ON `study_session` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'study_session' AND uid = (SELECT uid FROM study_session WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'study_session', (SELECT uid FROM study_session WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `chat_message_sync_ai` AFTER INSERT ON `chat_message` BEGIN
	UPDATE chat_message SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'chat_message' AND uid = (SELECT uid FROM chat_message WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'chat_message', (SELECT uid FROM chat_message WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `chat_message_sync_au` AFTER UPDATE OF `question`, `answer`, `supported`, `citations_json`, `model`, `cost_usd`, `created_at` ON `chat_message` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'chat_message' AND uid = (SELECT uid FROM chat_message WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'chat_message', (SELECT uid FROM chat_message WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `card_state_sync_ai` AFTER INSERT ON `card_state` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'card_state' AND uid = (SELECT uid FROM item WHERE id = new.item_id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'card_state', (SELECT uid FROM item WHERE id = new.item_id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `card_state_sync_au` AFTER UPDATE OF `item_id`, `fsrs_json`, `due`, `state`, `reps`, `lapses`, `updated_at` ON `card_state` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'card_state' AND uid = (SELECT uid FROM item WHERE id = new.item_id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'card_state', (SELECT uid FROM item WHERE id = new.item_id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `image_sync_ai` AFTER INSERT ON `image` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'image' AND uid = new.hash;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'image', new.hash, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `image_sync_au` AFTER UPDATE OF `hash`, `ext`, `mime`, `bytes`, `width`, `height`, `animated`, `created_at` ON `image` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'image' AND uid = new.hash;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'image', new.hash, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
-- Only these settings travel. The others, such as how this device counts time, stay where they are.
CREATE TRIGGER `meta_sync_ai` AFTER INSERT ON `meta`
WHEN new.key IN ('new_per_day', 'daily_goal', 'desired_retention', 'maximum_interval', 'learning_steps', 'relearning_steps',
	'enable_fuzz', 'practice.feedback', 'practice.confidence', 'study.interleave', 'time.dailyGoalMin') OR new.key LIKE 'reader.lastPage.%' BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'meta' AND uid = new.key;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'meta', new.key, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `meta_sync_au` AFTER UPDATE OF `key`, `value` ON `meta`
WHEN new.key IN ('new_per_day', 'daily_goal', 'desired_retention', 'maximum_interval', 'learning_steps', 'relearning_steps',
	'enable_fuzz', 'practice.feedback', 'practice.confidence', 'study.interleave', 'time.dailyGoalMin') OR new.key LIKE 'reader.lastPage.%' BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'meta' AND uid = new.key;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'meta', new.key, last_seq, last_stamp, device FROM writer;
END;
