-- Filename: 0016_folders_to_tags.sql
-- Created on: December 25, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The folders of the materials are gone: each material in one gets a tag with the name of the folder, and no material
-- is in a folder afterwards. The rows made here are the same on every device that converts its own copy, so the next
-- exchange finds nothing to choose between: the tag takes the identifier the app would give it and the date of the
-- material, and the folder a fixed date of deletion. A joined folder gives the name of the one that stayed. `lower`
-- of SQLite only knows ASCII, so the accented capitals are replaced one by one, as the app writes the identifier.
-- The tables of the folders stay, so that the format of the exchange does not change shape.

INSERT INTO material_tag (uid, material_id, title, created_at)
SELECT m.uid || ':' || replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(
	replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(
	lower(coalesce(s.name, f.name)),
	'Á', 'á'), 'À', 'à'), 'Â', 'â'), 'Ã', 'ã'), 'Ä', 'ä'), 'É', 'é'), 'È', 'è'), 'Ê', 'ê'), 'Ë', 'ë'), 'Í', 'í'),
	'Ì', 'ì'), 'Î', 'î'), 'Ï', 'ï'), 'Ó', 'ó'), 'Ò', 'ò'), 'Ô', 'ô'), 'Õ', 'õ'), 'Ö', 'ö'), 'Ú', 'ú'), 'Ù', 'ù'),
	'Û', 'û'), 'Ü', 'ü'), 'Ç', 'ç'), 'Ñ', 'ñ'),
	m.id, coalesce(s.name, f.name), m.created_at
FROM material m
JOIN material_folder f ON f.id = m.folder_id
LEFT JOIN material_folder s ON s.uid = f.merged_into
WHERE m.deleted_at IS NULL
	AND ((f.merged_into IS NULL AND f.deleted_at IS NULL) OR (s.uid IS NOT NULL AND s.deleted_at IS NULL))
ON CONFLICT (uid) DO UPDATE SET deleted_at = NULL WHERE material_tag.deleted_at IS NOT NULL;
--> statement-breakpoint
UPDATE material SET folder_id = NULL WHERE folder_id IS NOT NULL;
--> statement-breakpoint
UPDATE material_folder SET deleted_at = '2026-12-25T00:00:00.000Z' WHERE deleted_at IS NULL;
