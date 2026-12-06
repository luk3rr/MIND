-- Filename: 0001_sync_exchange.sql
-- Created on: December 6, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- What the exchange of changes of the collections between devices needs, as for the planning: the log of this database
-- has an identity, and what was already read from and by each peer is remembered. None of that travels. Two devices
-- may make a collection of the same name; the exchange keeps one and notes in `merged_into` where the other went.

-- The identity of the order of `change` in this copy. A database that another device or data folder made gets a new
-- one, and what was remembered about the peers is forgotten.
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
--> statement-breakpoint
-- The collection a joined collection went into (it is also marked as deleted); empty for any other.
ALTER TABLE `collection` ADD COLUMN `merged_into` text;
