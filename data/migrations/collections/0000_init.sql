-- Filename: 0000_init.sql
-- Created on: December 6, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The collections: named groups of workspaces, above the workspaces. The format is ready for the row by row
-- synchronization of BL-42 (nothing is exchanged yet): every row has a global identifier, is never removed (only
-- marked with `deleted_at`) and its last change is noted in `change` by triggers. There are no foreign keys: rows of
-- another device may arrive in any order, and what points to something deleted is resolved when it is read. The name
-- of a collection is unique among the live ones without regard to case; the app keeps that, the database does not, so
-- that applying the changes of another device can never fail on it.

CREATE TABLE `collection` (
	`uid` text PRIMARY KEY NOT NULL,
	`name` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
-- A workspace in a collection. `uid` is made from the pair, so two devices that put the same workspace in the same
-- collection make the same row; `workspace_uid` is the identity of the workspace across devices (`sync.workspace_id`),
-- never the number of `app.db`. Taking a workspace out marks `deleted_at`; putting it back clears the mark.
CREATE TABLE `collection_workspace` (
	`uid` text PRIMARY KEY NOT NULL,
	`collection_uid` text NOT NULL,
	`workspace_uid` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE INDEX `collection_workspace_workspace` ON `collection_workspace` (`workspace_uid`);
--> statement-breakpoint
-- The last change of each synced row: `seq` orders the changes inside this device, `stamp` and `device` say when and
-- where the change was made.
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
CREATE TRIGGER `collection_ai` AFTER INSERT ON `collection` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'collection' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'collection', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `collection_au` AFTER UPDATE ON `collection` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'collection' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'collection', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `collection_bd` BEFORE DELETE ON `collection` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `collection_workspace_ai` AFTER INSERT ON `collection_workspace` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'collection_workspace' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'collection_workspace', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `collection_workspace_au` AFTER UPDATE ON `collection_workspace` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'collection_workspace' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'collection_workspace', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `collection_workspace_bd` BEFORE DELETE ON `collection_workspace` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
