-- Filename: 0014_material_original.sql
-- Created on: December 8, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The original file of a material travels between devices. The row tells which file it is: `file_sha256` (the SHA-256
-- in lowercase hexadecimal) and `file_size` (bytes), both empty until the device that has the file computes them. The
-- table `original_local` is a cache of this device only, never exchanged: the hash already computed of each original
-- file here, so a file whose size and modification time did not change is not read again.

ALTER TABLE `material` ADD `file_sha256` text;
--> statement-breakpoint
ALTER TABLE `material` ADD `file_size` integer;
--> statement-breakpoint
CREATE TABLE `original_local` (
	`stored_path` text PRIMARY KEY NOT NULL,
	`sha256` text NOT NULL,
	`size` integer NOT NULL,
	`modified_ms` integer NOT NULL
);
--> statement-breakpoint
DROP TRIGGER `material_sync_au`;
--> statement-breakpoint
CREATE TRIGGER `material_sync_au` AFTER UPDATE OF `title`, `kind`, `filename`, `stored_path`, `status`, `page_count`, `char_count`, `ocr_confidence`, `error_code`, `error_detail`, `source_url`, `created_at`, `subject_user`, `subject_inferred`, `analyzed_at`, `deleted_at`, `folder_id`, `file_sha256`, `file_size` ON `material` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'material' AND uid = (SELECT uid FROM material WHERE id = new.id);
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'material', (SELECT uid FROM material WHERE id = new.id), last_seq, last_stamp, device FROM writer;
END;
