-- Filename: 0000_init.sql
-- Created on: December 4, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The study planning, above the workspaces. The format is ready for row by row synchronization between several
-- devices: every synced row has a global identifier, is never removed (only marked with `deleted_at`) and its last
-- change is noted in `change` by triggers. There are no foreign keys: rows of another device may arrive in any order,
-- and what points to something deleted is resolved when it is read.

CREATE TABLE `subject` (
	`uid` text PRIMARY KEY NOT NULL,
	`title` text NOT NULL,
	`rank` text NOT NULL,
	`workspace_uid` text,
	`seen_at` text,
	`completed_at` text,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE TABLE `lane` (
	`uid` text PRIMARY KEY NOT NULL,
	`subject_uid` text NOT NULL,
	`title` text NOT NULL,
	`state` text NOT NULL CHECK (`state` IN ('todo', 'doing', 'done')),
	`rank` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE TABLE `task` (
	`uid` text PRIMARY KEY NOT NULL,
	`subject_uid` text NOT NULL,
	`lane_uid` text NOT NULL,
	`parent_uid` text,
	`title` text NOT NULL,
	`stopped_at_note` text NOT NULL DEFAULT '',
	`review_note` text NOT NULL DEFAULT '',
	`due_date` text,
	`rank` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE TABLE `marker` (
	`uid` text PRIMARY KEY NOT NULL,
	`title` text NOT NULL,
	`rank` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE TABLE `task_marker` (
	`uid` text PRIMARY KEY NOT NULL,
	`task_uid` text NOT NULL,
	`marker_uid` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE TABLE `task_tag` (
	`uid` text PRIMARY KEY NOT NULL,
	`task_uid` text NOT NULL,
	`title` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE TABLE `queue` (
	`uid` text PRIMARY KEY NOT NULL,
	`current_uid` text,
	`created_at` text NOT NULL,
	`deleted_at` text
);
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
-- What this database writes changes with; it never travels. The app sets `now_ms` in every writing transaction.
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
-- The rows every device starts with have the same identifiers everywhere and are not changes (the triggers come after).
INSERT INTO `queue` (`uid`, `current_uid`, `created_at`) VALUES ('queue', NULL, '1970-01-01T00:00:00.000Z');
--> statement-breakpoint
INSERT INTO `marker` (`uid`, `title`, `rank`, `created_at`) VALUES
	('marker-theory', 'Teoria', 'h', '1970-01-01T00:00:00.000Z'),
	('marker-questions', 'Questões', 'p', '1970-01-01T00:00:00.000Z');
--> statement-breakpoint
CREATE TRIGGER `subject_ai` AFTER INSERT ON `subject` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'subject' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'subject', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `subject_au` AFTER UPDATE ON `subject` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'subject' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'subject', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `subject_bd` BEFORE DELETE ON `subject` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `lane_ai` AFTER INSERT ON `lane` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'lane' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'lane', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `lane_au` AFTER UPDATE ON `lane` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'lane' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'lane', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `lane_bd` BEFORE DELETE ON `lane` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `task_ai` AFTER INSERT ON `task` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'task' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'task', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `task_au` AFTER UPDATE ON `task` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'task' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'task', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `task_bd` BEFORE DELETE ON `task` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `marker_ai` AFTER INSERT ON `marker` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'marker' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'marker', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `marker_au` AFTER UPDATE ON `marker` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'marker' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'marker', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `marker_bd` BEFORE DELETE ON `marker` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `task_marker_ai` AFTER INSERT ON `task_marker` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'task_marker' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'task_marker', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `task_marker_au` AFTER UPDATE ON `task_marker` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'task_marker' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'task_marker', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `task_marker_bd` BEFORE DELETE ON `task_marker` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `task_tag_ai` AFTER INSERT ON `task_tag` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'task_tag' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'task_tag', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `task_tag_au` AFTER UPDATE ON `task_tag` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'task_tag' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'task_tag', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `task_tag_bd` BEFORE DELETE ON `task_tag` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `queue_ai` AFTER INSERT ON `queue` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'queue' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'queue', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `queue_au` AFTER UPDATE ON `queue` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'queue' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'queue', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `queue_bd` BEFORE DELETE ON `queue` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
