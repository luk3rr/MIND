-- Filename: 0018_material_read.sql
-- Created on: December 30, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- A PDF read to its end stays read: `reader.read.<material uid>` in `meta` is '1', or '0' once the person unmarks it,
-- and travels to the other devices like the reading position. The materials already at their last page start as read,
-- with the stamp 0, so that nothing the person writes later on any device loses to this conversion.
INSERT INTO `meta` (`key`, `value`)
	SELECT 'reader.read.' || m.`uid`, '1' FROM `material` m
	JOIN `meta` p ON p.`key` = 'reader.lastPage.' || m.`uid`
	WHERE m.`kind` = 'pdf' AND m.`deleted_at` IS NULL AND m.`page_count` > 0
		AND CAST(p.`value` AS INTEGER) >= m.`page_count`;
--> statement-breakpoint
INSERT INTO `change` (`entity`, `uid`, `seq`, `stamp`, `device`)
	SELECT 'meta', `key`, (SELECT `last_seq` FROM `writer`) + row_number() OVER (ORDER BY `key`), 0, ''
	FROM `meta` WHERE `key` LIKE 'reader.read.%';
--> statement-breakpoint
UPDATE `writer` SET `last_seq` = `last_seq` + (SELECT COUNT(*) FROM `meta` WHERE `key` LIKE 'reader.read.%');
--> statement-breakpoint
DROP TRIGGER `meta_sync_ai`;
--> statement-breakpoint
CREATE TRIGGER `meta_sync_ai` AFTER INSERT ON `meta`
WHEN new.key IN ('new_per_day', 'daily_goal', 'desired_retention', 'maximum_interval', 'learning_steps', 'relearning_steps',
	'enable_fuzz', 'practice.feedback', 'practice.confidence', 'study.interleave', 'time.dailyGoalMin',
	'workspace.name', 'workspace.archivedAt') OR new.key LIKE 'reader.lastPage.%' OR new.key LIKE 'reader.read.%' BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'meta' AND uid = new.key;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'meta', new.key, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
DROP TRIGGER `meta_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `meta_sync_au` AFTER UPDATE OF `key`, `value` ON `meta`
WHEN new.key IN ('new_per_day', 'daily_goal', 'desired_retention', 'maximum_interval', 'learning_steps', 'relearning_steps',
	'enable_fuzz', 'practice.feedback', 'practice.confidence', 'study.interleave', 'time.dailyGoalMin',
	'workspace.name', 'workspace.archivedAt') OR new.key LIKE 'reader.lastPage.%' OR new.key LIKE 'reader.read.%' BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'meta' AND uid = new.key;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'meta', new.key, last_seq, last_stamp, device FROM writer;
END;
