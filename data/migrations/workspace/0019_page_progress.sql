-- Filename: 0019_page_progress.sql
-- Created on: January 1, 2027
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The pages read of each material on each study day. A row belongs to one writer (its uid names the material, the day
-- and the writer), so two devices never write over each other. `ranges` holds the pages as `10-14,20`. Nothing is made
-- up for the time before this table.

CREATE TABLE `page_progress` (
	`uid` text PRIMARY KEY NOT NULL,
	`material_id` integer NOT NULL REFERENCES `material`(`id`),
	`day` text NOT NULL,
	`ranges` text NOT NULL
);
--> statement-breakpoint
CREATE INDEX `page_progress_day` ON `page_progress` (`day`);
--> statement-breakpoint
CREATE TRIGGER `page_progress_sync_ai` AFTER INSERT ON `page_progress` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'page_progress' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'page_progress', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `page_progress_sync_au` AFTER UPDATE OF `material_id`, `day`, `ranges` ON `page_progress` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'page_progress' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'page_progress', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `page_progress_bd` BEFORE DELETE ON `page_progress` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
