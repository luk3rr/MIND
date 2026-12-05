-- Filename: 0001_task_description.sql
-- Created on: December 4, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- A task has one free description instead of the two notes "where I stopped" and "what to review". Whatever was
-- written in either of them is kept in it.

ALTER TABLE `task` RENAME COLUMN `stopped_at_note` TO `description`;
--> statement-breakpoint
UPDATE `task`
SET `description` = CASE
	WHEN `description` = '' THEN 'Revisar: ' || `review_note`
	ELSE `description` || char(10) || char(10) || 'Revisar: ' || `review_note`
END
WHERE `review_note` <> '';
--> statement-breakpoint
ALTER TABLE `task` DROP COLUMN `review_note`;
