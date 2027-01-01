-- Filename: 0004_task_history.sql
-- Created on: January 1, 2027
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The history of the cards: one row for each thing that happened to a task, written once and never changed. The lane
-- names and states are those of the moment, so the history still reads after a lane is renamed or deleted. `origin`
-- says who did it (`manual` or `mcp`) and `fields` which fields an edit changed, never what was in them.

CREATE TABLE `task_event` (
	`uid` text PRIMARY KEY NOT NULL,
	`task_uid` text NOT NULL,
	`at` text NOT NULL,
	`kind` text NOT NULL CHECK (`kind` IN ('created', 'moved', 'edited', 'archived', 'restored')),
	`origin` text NOT NULL CHECK (`origin` IN ('manual', 'mcp')),
	`client` text,
	`from_subject_uid` text,
	`from_lane_uid` text,
	`from_lane` text,
	`from_state` text,
	`to_subject_uid` text,
	`to_lane_uid` text,
	`to_lane` text,
	`to_state` text,
	`fields` text NOT NULL DEFAULT '',
	`previous_uid` text,
	`deleted_at` text
);
--> statement-breakpoint
CREATE INDEX `task_event_task` ON `task_event` (`task_uid`, `at`);
--> statement-breakpoint
CREATE TRIGGER `task_event_ai` AFTER INSERT ON `task_event` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'task_event' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'task_event', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `task_event_au` AFTER UPDATE ON `task_event` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'task_event' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'task_event', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `task_event_bd` BEFORE DELETE ON `task_event` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
