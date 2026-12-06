-- Filename: 0013_material_folders_tags.sql
-- Created on: December 6, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- Folders and tags of the materials. A folder is a row of its own, made like a topic: a name that is taken by one live
-- folder only, deleting marks `deleted_at`, and two folders of one name that met on two devices are joined with
-- `merged_into`. A material is in one folder (`folder_id`) or in none; a link to a folder that is marked as deleted is
-- read as none. A tag is a row for each material and tag, made like the tags of a task: its `uid` is the one of the
-- material, a colon and the tag in lower case, so the same tag of the same material is one row on every device;
-- taking a tag away marks `deleted_at` and writing it again clears the mark.

CREATE TABLE `material_folder` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`name` text NOT NULL,
	`uid` text,
	`deleted_at` text,
	`merged_into` text
);
--> statement-breakpoint
CREATE UNIQUE INDEX `material_folder_uid` ON `material_folder` (`uid`);
--> statement-breakpoint
-- A name is taken only by a folder that is still there.
CREATE UNIQUE INDEX `material_folder_name_unique` ON `material_folder` (`name`) WHERE `deleted_at` IS NULL;
--> statement-breakpoint
ALTER TABLE `material` ADD `folder_id` integer REFERENCES `material_folder`(`id`);
--> statement-breakpoint
CREATE INDEX `material_folder_id` ON `material` (`folder_id`);
--> statement-breakpoint
CREATE TABLE `material_tag` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`uid` text NOT NULL,
	`material_id` integer NOT NULL REFERENCES `material`(`id`),
	`title` text NOT NULL,
	`created_at` text NOT NULL,
	`deleted_at` text
);
--> statement-breakpoint
CREATE UNIQUE INDEX `material_tag_uid` ON `material_tag` (`uid`);
--> statement-breakpoint
CREATE INDEX `material_tag_material` ON `material_tag` (`material_id`);
--> statement-breakpoint
DROP TRIGGER `material_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `material_sync_au` AFTER UPDATE OF `title`, `kind`, `filename`, `stored_path`, `status`, `page_count`, `char_count`, `ocr_confidence`, `error_code`, `error_detail`, `source_url`, `created_at`, `subject_user`, `subject_inferred`, `analyzed_at`, `deleted_at`, `folder_id` ON `material` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material' AND uid = (SELECT uid FROM material WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material', (SELECT uid FROM material WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `material_folder_sync_ai` AFTER INSERT ON `material_folder` BEGIN
	UPDATE material_folder SET uid = lower(hex(randomblob(16))) WHERE id = new.id AND uid IS NULL;
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material_folder' AND uid = (SELECT uid FROM material_folder WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material_folder', (SELECT uid FROM material_folder WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `material_folder_sync_au` AFTER UPDATE OF `name`, `deleted_at`, `merged_into` ON `material_folder` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material_folder' AND uid = (SELECT uid FROM material_folder WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material_folder', (SELECT uid FROM material_folder WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `material_folder_bd` BEFORE DELETE ON `material_folder` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE TRIGGER `material_tag_sync_ai` AFTER INSERT ON `material_tag` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material_tag' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material_tag', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `material_tag_sync_au` AFTER UPDATE OF `material_id`, `title`, `created_at`, `deleted_at` ON `material_tag` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material_tag' AND uid = new.uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material_tag', new.uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `material_tag_bd` BEFORE DELETE ON `material_tag` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
--> statement-breakpoint
CREATE VIEW `live_material_folder` AS SELECT * FROM material_folder WHERE deleted_at IS NULL;
--> statement-breakpoint
-- The tags that are there: not taken away, and of a material that is there.
CREATE VIEW `live_material_tag` AS SELECT * FROM material_tag
	WHERE deleted_at IS NULL AND EXISTS (SELECT 1 FROM material m WHERE m.id = material_tag.material_id AND m.deleted_at IS NULL);
