-- Filename: 0012_sync_exchange.sql
-- Created on: December 5, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- What the exchange of changes between devices needs: a topic that was joined into another says which one, the log of
-- this database has an identity, and what was already read from and by each peer is remembered. Only `merged_into`
-- travels; the other tables belong to this copy.

ALTER TABLE `topic` ADD `merged_into` text;
--> statement-breakpoint
DROP TRIGGER `topic_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `topic_sync_au` AFTER UPDATE OF `name`, `deleted_at`, `merged_into` ON `topic` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'topic' AND uid = (SELECT uid FROM topic WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'topic', (SELECT uid FROM topic WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
-- The identity of the order of `change` in this copy. A database that another device or data folder made gets a new
-- one, and what was remembered about the peers is forgotten. `born_log` and `born_seq` say which log a received whole
-- copy came from.
CREATE TABLE `sync_log` (
	`id` integer PRIMARY KEY NOT NULL CHECK (`id` = 1),
	`log_id` text NOT NULL,
	`owner` text NOT NULL,
	`born_log` text,
	`born_seq` integer
);
--> statement-breakpoint
-- Per log of a peer: the last of its changes applied here, and the last of ours it is known to have.
CREATE TABLE `sync_peer` (
	`log_id` text PRIMARY KEY NOT NULL,
	`received` integer NOT NULL,
	`seen` integer NOT NULL
);
--> statement-breakpoint
-- The versions of this copy that a change of another device replaced without having seen them.
CREATE TABLE `sync_discarded` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`entity` text NOT NULL,
	`uid` text NOT NULL,
	`values_json` text NOT NULL,
	`stamp` integer NOT NULL,
	`device` text NOT NULL,
	`replaced_at` integer NOT NULL
);
