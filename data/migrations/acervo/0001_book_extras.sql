-- Filename: 0001_book_extras.sql
-- Created on: December 7, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- What the person says about a book and who wrote it, all of it travelling with the book. `custom_title` is the name
-- the person gave the book: while it is set, it is the name shown, and the scan never changes it (`title` keeps the
-- name the files give). `hidden` keeps a book out of the catalog unless asked for. `author` comes from the Calibre
-- file or the PDF: null until the book was read for it, empty when nothing gives one.

ALTER TABLE `book` ADD COLUMN `custom_title` text;
--> statement-breakpoint
ALTER TABLE `book` ADD COLUMN `hidden` integer NOT NULL DEFAULT 0;
--> statement-breakpoint
ALTER TABLE `book` ADD COLUMN `author` text;
