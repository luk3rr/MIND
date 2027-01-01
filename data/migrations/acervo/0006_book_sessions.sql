-- Filename: 0006_book_sessions.sql
-- Created on: January 1, 2027
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The time spent reading the books of the catalog, one row for each interval. A book is read with no workspace open, so
-- the time of it is kept with the catalog and goes to every device with it. A removed interval is only marked.

CREATE TABLE `book_session` (
	`uid` text PRIMARY KEY NOT NULL,
	`book_uid` text NOT NULL,
	`started_at` text NOT NULL,
	`ended_at` text NOT NULL,
	`seconds` integer NOT NULL,
	`day` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE INDEX `book_session_day` ON `book_session` (`day`);
--> statement-breakpoint
CREATE TRIGGER `book_session_sync_ai` AFTER INSERT ON `book_session` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_session' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_session', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_session_sync_au` AFTER UPDATE OF `book_uid`, `started_at`, `ended_at`, `seconds`, `day`, `deleted_at` ON `book_session` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_session' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_session', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_session_bd` BEFORE DELETE ON `book_session` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
