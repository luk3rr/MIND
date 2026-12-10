-- Filename: 0002_sync.sql
-- Created on: December 9, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The catalog goes to every paired device. What another device needs to show and fetch a book travels with it (size,
-- pages, the picture of its cover) and so does which devices have its file (`book_copy`). Where the file is on this
-- device is a fact of this device: `rel_path` moves to `book_file` too, and `book.rel_path` stays only as the name to
-- save a copy under. `book_wish` holds the books this device asked for and does not have yet. The `sync_*` tables
-- are those of the other exchanged databases.

ALTER TABLE `book` ADD COLUMN `size` integer;
--> statement-breakpoint
ALTER TABLE `book` ADD COLUMN `pages` integer;
--> statement-breakpoint
ALTER TABLE `book` ADD COLUMN `cover_hash` text;
--> statement-breakpoint
ALTER TABLE `book` ADD COLUMN `cover_ext` text;
--> statement-breakpoint
-- Where the file is under the folder of the books of this device, with `/`.
ALTER TABLE `book_file` ADD COLUMN `rel_path` text NOT NULL DEFAULT '';
--> statement-breakpoint
-- The SHA-256 of the file as it was last read here, with its size and date; empty until it is read.
ALTER TABLE `book_file` ADD COLUMN `hash` text;
--> statement-breakpoint
-- Whether the app made the file (downloaded or added): only such a file is ever deleted.
ALTER TABLE `book_file` ADD COLUMN `managed` integer NOT NULL DEFAULT 0;
--> statement-breakpoint
UPDATE `book_file` SET `rel_path` = (SELECT `rel_path` FROM `book` WHERE `book`.`uid` = `book_file`.`book_uid`)
	WHERE `book_uid` IN (SELECT `uid` FROM `book`);
--> statement-breakpoint
UPDATE `book` SET
	`size` = (SELECT `size` FROM `book_file` WHERE `book_uid` = `book`.`uid` AND `size` > 0),
	`pages` = (SELECT `pages` FROM `book_file` WHERE `book_uid` = `book`.`uid`)
	WHERE `uid` IN (SELECT `book_uid` FROM `book_file`);
--> statement-breakpoint
-- A device that has the file of a book; one row per book and device (`uid` is `book:device`), marked as deleted when
-- the file leaves that device.
CREATE TABLE `book_copy` (
	`uid` text PRIMARY KEY NOT NULL,
	`book_uid` text NOT NULL,
	`device` text NOT NULL,
	`device_name` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE INDEX `book_copy_book` ON `book_copy` (`book_uid`);
--> statement-breakpoint
CREATE TABLE `book_wish` (
	`book_uid` text PRIMARY KEY NOT NULL,
	`asked_at` text NOT NULL
);
--> statement-breakpoint
CREATE TRIGGER `book_copy_ai` AFTER INSERT ON `book_copy` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_copy' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_copy', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_copy_au` AFTER UPDATE ON `book_copy` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_copy' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_copy', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_copy_bd` BEFORE DELETE ON `book_copy` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TABLE `sync_log` (
	`id` integer PRIMARY KEY NOT NULL CHECK (`id` = 1),
	`log_id` text NOT NULL,
	`owner` text NOT NULL,
	`born_log` text,
	`born_seq` integer
);
--> statement-breakpoint
CREATE TABLE `sync_peer` (
	`log_id` text PRIMARY KEY NOT NULL,
	`received` integer NOT NULL,
	`seen` integer NOT NULL
);
--> statement-breakpoint
CREATE TABLE `sync_discarded` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`entity` text NOT NULL,
	`uid` text NOT NULL,
	`values_json` text NOT NULL,
	`stamp` integer NOT NULL,
	`device` text NOT NULL,
	`replaced_at` integer NOT NULL
);
