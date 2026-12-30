-- Filename: 0004_book_read.sql
-- Created on: December 30, 2026
-- Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
--
-- Whether a book was read, apart from where the person is in it, so that reading a page on one device never takes the
-- mark another one made. The books already at their last page start as read, with the stamp 0, so that nothing the
-- person writes later on any device loses to this conversion.

CREATE TABLE `book_read` (
	`book_uid` text PRIMARY KEY NOT NULL,
	`read` integer NOT NULL
);
--> statement-breakpoint
INSERT INTO `book_read` (`book_uid`, `read`)
	SELECT b.`uid`, 1 FROM `book` b
	JOIN `book_state` s ON s.`book_uid` = b.`uid`
	LEFT JOIN `book_file` f ON f.`book_uid` = b.`uid`
	WHERE b.`deleted_at` IS NULL AND s.`opened_at` IS NOT NULL AND coalesce(f.`pages`, b.`pages`) > 0
		AND s.`page` >= coalesce(f.`pages`, b.`pages`);
--> statement-breakpoint
INSERT INTO `change` (`entity`, `uid`, `seq`, `stamp`, `device`)
	SELECT 'book_read', `book_uid`, (SELECT `last_seq` FROM `writer`) + row_number() OVER (ORDER BY `book_uid`), 0, ''
	FROM `book_read`;
--> statement-breakpoint
UPDATE `writer` SET `last_seq` = `last_seq` + (SELECT COUNT(*) FROM `book_read`);
--> statement-breakpoint
CREATE TRIGGER `book_read_sync_ai` AFTER INSERT ON `book_read` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_read' AND uid = new.book_uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_read', new.book_uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_read_sync_au` AFTER UPDATE ON `book_read` BEGIN
	UPDATE writer SET last_seq = last_seq + 1, last_stamp = max(now_ms, last_stamp + 1);
	DELETE FROM change WHERE entity = 'book_read' AND uid = new.book_uid;
	INSERT INTO change (entity, uid, seq, stamp, device) SELECT 'book_read', new.book_uid, last_seq, last_stamp, device FROM writer;
END;
--> statement-breakpoint
CREATE TRIGGER `book_read_bd` BEFORE DELETE ON `book_read` BEGIN
	SELECT RAISE(ABORT, 'synced rows are marked as deleted, never removed');
END;
