-- Filename: 0000_init.sql
-- Created on: December 7, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The book catalog (the Acervo): the PDFs of the folder the person chose, above the workspaces. The format is ready
-- for the row by row synchronization of BL-42 (nothing is exchanged yet), like `collections.db`: what travels has a
-- global identifier, is never removed (only marked with `deleted_at`) and its last change is noted in `change` by
-- triggers. What is a fact about the files of this device (size, date, whether the file is there, the cover) is in
-- `book_file`, which never travels and has no triggers. There are no foreign keys: rows of another device may arrive
-- in any order.

-- A book. `rel_path` is relative to the folder of the catalog and uses `/`; the folder itself is a preference of the
-- device, never stored here. `content_hash` is the SHA-256 of the file when it was last read, empty until the book is
-- opened; it detects a change and recognizes a file that was moved, it is not the identity of the book.
CREATE TABLE `book` (
	`uid` text PRIMARY KEY NOT NULL,
	`rel_path` text NOT NULL,
	`format` text NOT NULL,
	`title` text NOT NULL,
	`content_hash` text,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE INDEX `book_rel_path` ON `book` (`rel_path`);
--> statement-breakpoint
-- Where the person is in a book. `book_uid` is the uid of the book, so every device makes the same row. A null `zoom`
-- fits the page to the width; a null `continuous` follows the way of reading the app is at.
CREATE TABLE `book_state` (
	`book_uid` text PRIMARY KEY NOT NULL,
	`page` integer NOT NULL,
	`zoom` real,
	`continuous` integer,
	`opened_at` text
);
--> statement-breakpoint
-- What this device knows about the file of a book. `status` is `new` (to be read by the scan), `ok`, `missing`,
-- `locked` or `broken`; `pages` is the page count, empty until the file was read.
CREATE TABLE `book_file` (
	`book_uid` text PRIMARY KEY NOT NULL,
	`size` integer NOT NULL,
	`modified_ms` integer NOT NULL,
	`status` text NOT NULL,
	`pages` integer,
	`cover_name` text,
	`title_source` text NOT NULL,
	`seen_at` text NOT NULL
);
--> statement-breakpoint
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
CREATE TRIGGER `book_ai` AFTER INSERT ON `book` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_au` AFTER UPDATE ON `book` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_bd` BEFORE DELETE ON `book` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `book_state_ai` AFTER INSERT ON `book_state` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_state' AND uid = new.book_uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_state', new.book_uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_state_au` AFTER UPDATE ON `book_state` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_state' AND uid = new.book_uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_state', new.book_uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_state_bd` BEFORE DELETE ON `book_state` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
