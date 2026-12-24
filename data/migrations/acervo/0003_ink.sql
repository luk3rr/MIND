-- Filename: 0003_ink.sql
-- Created on: December 24, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The drawings on the pages of the books, one row for each stroke or shape, kept apart from the file. `data` is the
-- JSON of the shape, in points of the page. Erasing marks `deleted_at` and undoing it clears the mark.

CREATE TABLE `book_ink` (
	`uid` text PRIMARY KEY NOT NULL,
	`book_uid` text NOT NULL,
	`page` integer NOT NULL,
	`data` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE INDEX `book_ink_document` ON `book_ink` (`book_uid`);
--> statement-breakpoint
CREATE TRIGGER `book_ink_sync_ai` AFTER INSERT ON `book_ink` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_ink' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_ink', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_ink_sync_au` AFTER UPDATE OF `book_uid`, `page`, `data`, `created_at`, `deleted_at` ON `book_ink` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_ink' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_ink', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_ink_bd` BEFORE DELETE ON `book_ink` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
