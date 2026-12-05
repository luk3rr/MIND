-- Filename: 0011_sync_review_facts.sql
-- Created on: December 4, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- Counters cannot be added up across devices, so what the review decided becomes a fact of the item: how it was
-- approved and whether it was discarded as a draft. The counts of a run are those facts plus what its old columns
-- still hold: only what could not be hung on an item stays there. A review also says where it was made.

ALTER TABLE `item` ADD `review_approval` text CHECK (`review_approval` IN ('unedited', 'edited'));
--> statement-breakpoint
ALTER TABLE `item` ADD `review_discarded` integer DEFAULT 0 NOT NULL;
--> statement-breakpoint
-- Empty for the reviews made before this: they count as made on the device that holds them.
ALTER TABLE `review_log` ADD `device` text;
--> statement-breakpoint
DROP TRIGGER `generation_run_sync_au`;
--> statement-breakpoint
-- Which items take the approvals a run counted: first the ones never edited, which are the unedited ones.
CREATE TEMP TABLE `_approval` AS
SELECT `i`.`id` AS `id`, CASE
		WHEN `i`.`n` <= min(`r`.`approved_unedited`, `r`.`approved`) THEN 'unedited'
		WHEN `i`.`n` <= `r`.`approved` THEN 'edited'
	END AS `fact`
FROM (
	SELECT `id`, `run_id`, row_number() OVER (PARTITION BY `run_id` ORDER BY `edited`, `id`) AS `n`
	FROM `item` WHERE `approved_at` IS NOT NULL
) `i`
INNER JOIN `generation_run` `r` ON `r`.`id` = `i`.`run_id`;
--> statement-breakpoint
DELETE FROM `_approval` WHERE `fact` IS NULL;
--> statement-breakpoint
CREATE UNIQUE INDEX `temp`.`_approval_id` ON `_approval` (`id`);
--> statement-breakpoint
UPDATE `item` SET `review_approval` = (SELECT `fact` FROM `_approval` `a` WHERE `a`.`id` = `item`.`id`)
	WHERE `id` IN (SELECT `id` FROM `_approval`);
--> statement-breakpoint
DROP TABLE `_approval`;
--> statement-breakpoint
CREATE TEMP TABLE `_discard` AS
SELECT `i`.`id` AS `id`
FROM (
	SELECT `id`, `run_id`, row_number() OVER (PARTITION BY `run_id` ORDER BY `id`) AS `n`
	FROM `item` WHERE `status` = 'discarded' AND `approved_at` IS NULL
) `i`
INNER JOIN `generation_run` `r` ON `r`.`id` = `i`.`run_id`
WHERE `i`.`n` <= `r`.`discarded_review`;
--> statement-breakpoint
UPDATE `item` SET `review_discarded` = 1 WHERE `id` IN (SELECT `id` FROM `_discard`);
--> statement-breakpoint
DROP TABLE `_discard`;
--> statement-breakpoint
-- What stays in the columns is what no item took.
UPDATE `generation_run` SET
	`approved` = `approved` - (SELECT count(*) FROM `item` `i` WHERE `i`.`run_id` = `generation_run`.`id`
		AND `i`.`review_approval` IS NOT NULL),
	`approved_unedited` = `approved_unedited` - (SELECT count(*) FROM `item` `i` WHERE `i`.`run_id` = `generation_run`.`id`
		AND `i`.`review_approval` = 'unedited'),
	`discarded_review` = `discarded_review` - (SELECT count(*) FROM `item` `i` WHERE `i`.`run_id` = `generation_run`.`id`
		AND `i`.`review_discarded` = 1)
WHERE `id` IN (SELECT `run_id` FROM `item` WHERE `review_approval` IS NOT NULL OR `review_discarded` = 1);
--> statement-breakpoint
CREATE TRIGGER `generation_run_sync_au` AFTER UPDATE OF `kind`, `subtype`, `material_id`, `page_from`, `page_to`, `topic_id`, `model`, `requested`, `generated`, `discarded_no_source`, `discarded_invalid`, `discarded_duplicate`, `discarded_unsupported`, `discarded_out_of_scope`, `rounds`, `with_analysis`, `approved`, `approved_unedited`, `discarded_review`, `cost_usd`, `status`, `discard_log`, `error_code`, `error_detail`, `created_at`, `finished_at` ON `generation_run` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'generation_run' AND uid = (SELECT uid FROM generation_run WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'generation_run', (SELECT uid FROM generation_run WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `item_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `item_sync_au` AFTER UPDATE OF `run_id`, `kind`, `subtype`, `payload_json`, `payload_version`, `status`, `topic_id`, `chunk_id`, `source_title`, `source_page`, `quote`, `edited`, `origin`, `origin_item_id`, `created_at`, `approved_at`, `review_approval`, `review_discarded` ON `item` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'item' AND uid = (SELECT uid FROM item WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'item', (SELECT uid FROM item WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `review_log_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `review_log_sync_au` AFTER UPDATE OF `item_id`, `rating`, `reviewed_at`, `previous_state_json`, `duration_ms`, `day`, `deleted_at`, `device` ON `review_log` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'review_log' AND uid = (SELECT uid FROM review_log WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'review_log', (SELECT uid FROM review_log WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `review_log_sync_ai`;
--> statement-breakpoint
CREATE TRIGGER `review_log_sync_ai` AFTER INSERT ON `review_log` BEGIN
	UPDATE review_log SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE review_log SET device = (SELECT device FROM writer) WHERE id = new.id AND device IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'review_log' AND uid = (SELECT uid FROM review_log WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'review_log', (SELECT uid FROM review_log WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP VIEW `live_item`;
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
	item.uid,
	item.review_approval,
	item.review_discarded
	FROM item;
--> statement-breakpoint
DROP VIEW `live_generation_run`;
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
	generation_run.approved + (SELECT count(*) FROM item i WHERE i.run_id = generation_run.id
		AND i.review_approval IS NOT NULL) AS approved,
	generation_run.approved_unedited + (SELECT count(*) FROM item i WHERE i.run_id = generation_run.id
		AND i.review_approval = 'unedited') AS approved_unedited,
	generation_run.discarded_review + (SELECT count(*) FROM item i WHERE i.run_id = generation_run.id
		AND i.review_discarded = 1) AS discarded_review,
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
-- The statistics count the reviews that are still there: the indexes answer that without reading the rows.
DROP INDEX `ix_review_log_day`;
--> statement-breakpoint
CREATE INDEX `ix_review_log_day` ON `review_log` (`day`, `deleted_at`);
--> statement-breakpoint
DROP INDEX `ix_review_log_item`;
--> statement-breakpoint
CREATE INDEX `ix_review_log_item` ON `review_log` (`item_id`, `reviewed_at`, `rating`, `deleted_at`);
