-- Filename: 0003_card_ids.sql
-- Created on: December 26, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- The identifiers of the cards, such as PORT-12: the board of a subject has a prefix and each of its tasks a number.
-- `former_numbers` keeps the places a task had on other boards (`subjectUid:number`, separated by spaces), so that an
-- old identifier still finds it and its number is never given again.

ALTER TABLE `subject` ADD COLUMN `prefix` text;
--> statement-breakpoint
ALTER TABLE `task` ADD COLUMN `number` integer;
--> statement-breakpoint
ALTER TABLE `task` ADD COLUMN `former_numbers` text NOT NULL DEFAULT '';
