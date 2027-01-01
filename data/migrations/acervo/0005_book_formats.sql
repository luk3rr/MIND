-- Filename: 0005_book_formats.sql
-- Created on: December 31, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- A book may have several files, one for each format. `book_format` says which formats a book has and what each file
-- holds (size, hash of its content, the name to save a copy under); it travels, its `uid` is `book:format` so every
-- device makes the same row, and a format that left is marked with `deleted_at` and may come back. `book_position` is
-- where the person is in a flowing format (chapter and characters before the top of the page, which do not change with
-- the size of the letter); it travels too. What this device knows about its files (`book_file`) is now kept for each
-- book and format, and so are the copies other devices have (`book_copy`).
--
-- Each book that exists becomes a `pdf` format, with the stamp 0, so that every device makes the same rows and
-- anything written later wins over them.

CREATE TABLE `book_format` (
	`uid` text PRIMARY KEY NOT NULL,
	`book_uid` text NOT NULL,
	`format` text NOT NULL,
	`size` integer,
	`content_hash` text,
	`file_name` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE INDEX `book_format_book` ON `book_format` (`book_uid`);
--> statement-breakpoint
CREATE TABLE `book_position` (
	`uid` text PRIMARY KEY NOT NULL,
	`book_uid` text NOT NULL,
	`format` text NOT NULL,
	`chapter` integer NOT NULL,
	`char_offset` integer NOT NULL,
	`fraction` real NOT NULL
);
--> statement-breakpoint
INSERT INTO `book_format` (`uid`, `book_uid`, `format`, `size`, `content_hash`, `file_name`)
	SELECT `uid` || ':pdf', `uid`, 'pdf', `size`, `content_hash`,
		replace(`rel_path`, rtrim(`rel_path`, replace(`rel_path`, '/', '')), '')
	FROM `book` WHERE `deleted_at` IS NULL;
--> statement-breakpoint
INSERT INTO `change` (`entity`, `uid`, `seq`, `stamp`, `device`)
	SELECT 'book_format', `uid`, (SELECT `last_seq` FROM `writer`) + row_number() OVER (ORDER BY `uid`), 0, ''
	FROM `book_format`;
--> statement-breakpoint
UPDATE `writer` SET `last_seq` = `last_seq` + (SELECT COUNT(*) FROM `book_format`);
--> statement-breakpoint
CREATE TABLE `book_file_formats` (
	`book_uid` text NOT NULL,
	`format` text NOT NULL,
	`size` integer NOT NULL,
	`modified_ms` integer NOT NULL,
	`status` text NOT NULL,
	`pages` integer,
	`cover_name` text,
	`title_source` text NOT NULL,
	`seen_at` text NOT NULL,
	`rel_path` text NOT NULL DEFAULT '',
	`hash` text,
	`managed` integer NOT NULL DEFAULT 0,
	PRIMARY KEY (`book_uid`, `format`)
);
--> statement-breakpoint
INSERT INTO `book_file_formats` (`book_uid`, `format`, `size`, `modified_ms`, `status`, `pages`, `cover_name`,
		`title_source`, `seen_at`, `rel_path`, `hash`, `managed`)
	SELECT `book_uid`, 'pdf', `size`, `modified_ms`, `status`, `pages`, `cover_name`, `title_source`, `seen_at`,
		`rel_path`, `hash`, `managed`
	FROM `book_file`;
--> statement-breakpoint
DROP TABLE `book_file`;
--> statement-breakpoint
ALTER TABLE `book_file_formats` RENAME TO `book_file`;
--> statement-breakpoint
-- The copies made before are of the PDF; their `uid` stays `book:device`, and another format's is `book:device:format`.
ALTER TABLE `book_copy` ADD COLUMN `format` text NOT NULL DEFAULT 'pdf';
--> statement-breakpoint
-- The format asked for; null is the one that opens.
ALTER TABLE `book_wish` ADD COLUMN `format` text;
--> statement-breakpoint
CREATE TRIGGER `book_format_ai` AFTER INSERT ON `book_format` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_format' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_format', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_format_au` AFTER UPDATE ON `book_format` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_format' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_format', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_format_bd` BEFORE DELETE ON `book_format` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `book_position_ai` AFTER INSERT ON `book_position` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_position' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_position', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_position_au` AFTER UPDATE ON `book_position` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_position' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_position', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_position_bd` BEFORE DELETE ON `book_position` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
