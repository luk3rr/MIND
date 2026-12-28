-- Filename: 0017_sync_workspace_name.sql
-- Created on: December 28, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The name of a workspace and when it was archived travel to the other devices, like the study settings.
DROP TRIGGER `meta_sync_ai`;
--> statement-breakpoint
CREATE TRIGGER `meta_sync_ai` AFTER INSERT ON `meta`
WHEN new.key IN ('new_per_day', 'daily_goal', 'desired_retention', 'maximum_interval', 'learning_steps', 'relearning_steps',
	'enable_fuzz', 'practice.feedback', 'practice.confidence', 'study.interleave', 'time.dailyGoalMin',
	'workspace.name', 'workspace.archivedAt') OR new.key LIKE 'reader.lastPage.%' BEGIN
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
	'workspace.name', 'workspace.archivedAt') OR new.key LIKE 'reader.lastPage.%' BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'meta' AND uid = new.key;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'meta', new.key, last_seq, last_stamp, device FROM writer;
END;
