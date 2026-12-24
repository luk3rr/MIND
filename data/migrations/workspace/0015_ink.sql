-- Filename: 0015_ink.sql
-- Created on: December 24, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The drawings on the pages of the materials, one row for each stroke or shape, kept apart from the file. `data` is the
-- JSON of the shape, in points of the page. Erasing marks `deleted_at` and undoing it clears the mark.

CREATE TABLE `ink` (
	`uid` text PRIMARY KEY NOT NULL,
	`material_id` integer NOT NULL REFERENCES `material`(`id`),
	`page` integer NOT NULL,
	`data` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE INDEX `ink_document` ON `ink` (`material_id`);
--> statement-breakpoint
CREATE TRIGGER `ink_sync_ai` AFTER INSERT ON `ink` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'ink' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'ink', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `ink_sync_au` AFTER UPDATE OF `material_id`, `page`, `data`, `created_at`, `deleted_at` ON `ink` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'ink' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'ink', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `ink_bd` BEFORE DELETE ON `ink` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
