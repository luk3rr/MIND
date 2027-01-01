# MIND LAN sync protocol, version 14

This document is the contract of the local-network synchronization between MIND devices. It is neutral: any implementation that follows the rules and passes the test vectors in `fixtures/sync/vectors.json` interoperates. The vectors are a static JSON file, written once and independent of any implementation; the Kotlin tests read them as they are.

## 1. Scope and goals

- Two or more devices that belong to the same person exchange the study data of a workspace, their study planning, their collections of workspaces and their catalog of books, over the local network, with both apps open.
- What is exchanged is the **rows that changed** in a workspace database, merged one by one; a whole copy of the database (a **snapshot**) goes to a device that does not have the workspace yet. Image files go with them, identified by hash, and the original files of the materials follow in the background (section 7).
- Never exchanged: the AI provider key, the consent record, the device settings, the cost ledger and the model prices. They live in the device-local `app.db` and in the system secret store; of the databases, only `workspace.db`, `planning.db`, `collections.db` and `acervo.db` are read.
- No cloud, no accounts. The protocol is only offered while the user has turned synchronization on.

## 2. Identities

- **Device id**: a random UUID created once per installation.
- **Certificate**: a self-signed certificate per device. The **fingerprint** is the SHA-256 of the DER certificate in lowercase hexadecimal (64 characters).
- **Workspace sync id**: a UUID stored in the `meta` table of `workspace.db` under `sync.workspace_id`, created the first time the workspace takes part in synchronization (every workspace does, while synchronization is on). It identifies the workspace on every device; the integer id of `app.db` is local.

## 3. Changes, order and logs

### Rows and changes

The synced tables of a workspace are, in this order (each after the ones its rows point to): `topic`, `material_folder`, `material`, `material_tag`, `ink`, `chunk`, `generation_run`, `item`, `card_state`, `review_log`, `attempt`, `pretest_attempt`, `study_session`, `page_progress`, `chat_message`, `image`, `meta` (only the study settings, the reading positions, the read marks and the name and archiving of the workspace). The columns of each that travel are those of the workspace format; local numbers (`id`, job ids) never travel.

- A row is told apart on every device by its **uid**: its own column `uid`; for `card_state`, the uid of its item; for `image`, the hash; for `meta`, the key.
- A column that points at another row travels as that row's uid. So do the `chunkId` and `materialId` inside the citations of a chat answer; a citation of something that is no longer in the sender's database holds `null` on the wire and `0` in a database.
- Each database keeps, per row, only its **last change**: `seq` (the order in this database), `stamp` and `device`. `stamp` is `max(now, last stamp of this database + 1)` in epoch milliseconds; `device` is the writer of the copy. A row unchanged since the format got marks travels with stamp `0` and an empty device.
- Rows are never removed: deleting writes `deleted_at`.

A change is `{ entity, uid, stamp, device, values }`, where `values` holds every column of the row that travels. A batch is `{ logId, since, upTo, changes }`.

### The name and the archiving of a workspace

Two keys of `meta` carry what the device-local registry shows: `workspace.name` and `workspace.archivedAt` (an instant; empty means in use). They are written when the person renames, archives or restores a workspace, and they merge like any setting: the greater stamp stays. A workspace never renamed nor archived has neither key, and each device keeps the name it had. After every exchange a device brings its registry up to these keys; when the name belongs to another workspace of the device, it is shown with a number (`Name (2)`) and the row is not rewritten. A workspace imported from a backup as a new one takes the name it is given there and is in use.

### Read marks

Whether a PDF was read is kept apart from where the person is in it, so that reading a page never takes a mark another device made. For a material it is the `meta` key `reader.read.<uid of the material>`, for a book the row of `book_read` with the uid of the book; `1` is read, `0` unmarked by the person, and the greater stamp stays. The marks made when a database is converted (a PDF already at its last page) have stamp `0` and an empty device, so anything written later wins over them.

### Pages read

`page_progress` (a workspace: `material_id` as the uid of the material, `day`, `ranges`) and `book_progress` (the catalog: `book_uid`, `day`, `ranges`) hold the pages one device read of a document on a study day, as ordered ranges such as `10-14,20`. The uid is the uid of the material or book, the day and the writer of the device joined by colons, so each row has one author and two devices never write over each other; whoever reads joins the ranges of a document and day. The greater stamp stays, a version that loses is not kept, and rows are never removed.

### The planning

The study planning (`planning.db`) is one database per data folder, above the workspaces. Its synced tables are `subject`, `lane`, `task`, `marker`, `task_marker`, `task_tag`, `queue` and `task_event`; every column travels as it is, and the uid of a row is its own column `uid` (`task_marker` and `task_tag` make it from the pair they stand for; `queue` is the single row `queue`). Its changes, log identity and cursors follow the rules of this section. It goes to **every paired device**, under the sync id `planning`, and has its own schema revision.

**History of the cards.** A row of `task_event` says one thing that happened to a task: `task_uid`, `at`, `kind` (`created`, `moved`, `edited`, `archived` or `restored`), `origin` (`manual` or `mcp`) with the name of the `client`, where the card came from and went to (`from_*` and `to_*`: subject, lane, and the name and state the lane had then), `fields` (which fields an edit changed, never their content) and `previous_uid` (the archived card a restored copy came from). The device that makes a change writes the row in the same transaction; a device that receives the change receives the row and writes none of its own. Rows have random uids and are never changed, so two devices only ever add to the history. Cards that existed before have no rows for what happened to them until then.

**Identifiers of the cards.** A card is called `<subject.prefix>-<task.number>`. A device numbers a card as it creates it, so two devices may give the same number while apart, or the same prefix to two subjects. After applying a batch of the planning, each device settles this from the rows alone, and writes the result as changes of its own: of two subjects with one prefix, the one created first (`created_at`, then uid) keeps it and the other is left without one; of live tasks of a subject with one number, the one created first (`created_at`, `rank`, uid) keeps it and the others take the next numbers; a live task without a number takes the next one. The next number is one above the greatest ever used on that board, deleted tasks and `former_numbers` included.

### The collections

The collections of workspaces (`collections.db`) are one database per data folder, like the planning. Its synced tables are `collection` (`name`, `created_at`, `deleted_at`, `merged_into`) and `collection_workspace` (`collection_uid`, `workspace_uid`, `created_at`, `deleted_at`); every column travels as it is. The uid of a `collection_workspace` row is made from the pair, `collection_uid` and `workspace_uid` joined by a colon, so two devices that put the same workspace in the same collection make the same row; `workspace_uid` is the identity of the workspace across devices (its sync id), never the local number. The collections go to **every paired device**, under the sync id `collections`, with their own schema revision, and follow the rules of this section: the changes, the log identity and the cursors are the ones of the planning.

At most one live collection has a given name, compared without case. When two meet, they are joined as the topics are (see below): the one with the greater uid is marked deleted with `merged_into` set to the smaller. What was put in a joined collection counts as put in the one that stayed; the rows of `collection_workspace` are not rewritten, they are read through `merged_into` (so no device records a change for it, and a workspace put in both is listed once).

### The catalog of books

The catalog of books (`acervo.db`) is one database per data folder, like the planning. Its synced tables are `book`, `book_format` (one format of a book: the uid of the book and the format joined by a colon, with `size`, `content_hash`, `file_name` and `deleted_at`), `book_position` (where the person is in a flowing format, keyed the same way: `chapter`, `char_offset`, the characters of the chapter, spaces and hyphens apart, before the top of the page, and `fraction` of the book), `book_state` (where the person is in the pages of a book, keyed by the uid of the book), `book_read` (whether it was read, keyed the same way), `book_ink` (the drawings on its pages, see below), `book_session` (one interval of reading a book: `book_uid`, `started_at`, `ended_at`, `seconds`, `day` and `deleted_at`; its uid is random, so reading on two devices adds up) and `book_progress` (the pages read of a book on a study day, see below), `book_copy` (which device has a file: the uid of the book and the writer of the device joined by a colon, followed by another colon and the format when it is not `pdf`, with `format`, `device_name` and `deleted_at`). The columns of a book that travel describe it (names, author, `format`, the one it opens with, `size`, `pages`, `cover_hash`, `cover_ext`); the hash and size of each file are in its `book_format`. what a device knows about its own file and the books it asked for (`book_file`, `book_wish`) never travel. It goes to **every paired device**, under the sync id `acervo`, with its own schema revision, and follows the rules of this section. For `book` and `book_session`, deletion wins; a format that was removed may come back, so the greater stamp stays there. A version that loses is not kept. A catalog of an earlier version is converted when it is first opened for writing, after a copy of it is kept: each live book becomes a `book_format` of `pdf`, with stamp `0` and an empty device, so every device makes the same rows and anything written later wins over them.

### Which version stays

Two versions of a row are compared the same way on every device, and the greater one stays:

1. For topics, folders and collections, a version that was joined into another row (`merged_into` set) is above one that was not; of two joins, the one into the smaller uid is greater.
2. For `topic`, `material_folder`, `material`, `review_log`, `study_session` and `chat_message`, in the planning for `subject`, `lane`, `task` and `marker`, in the collections for `collection` and in the catalog of books for `book` and `book_session`, a deleted version is above any live one: deletion wins.
3. Then the greater `stamp`, then the greater `device`, then the greater content (the columns by name, written as `name=value` and joined by U+0000).

The order is total, so devices that received the same versions in any order hold the same rows. A version that loses to one that did not see it is kept on the device that merges (never for `card_state`, which follows from the reviews).

### Tags of the materials (and the folders of earlier versions)

The app no longer has folders of materials: the migration `0016_folders_to_tags.sql` turns the folder of each material into a tag with its name, empties `folder_id` and marks every folder as deleted. It writes the same rows on every device that converts its own copy (the uid of the tag as below, the `created_at` of the material and a fixed `deleted_at` for the folders), so the next exchange finds nothing to choose between. The table `material_folder` and the column `folder_id` stay, with their rules, so that the format of the exchange keeps its shape: `folder_id` travels as the uid of the folder (empty means none), deletion wins over a live folder, and two live folders with one name are joined like the topics below.

A tag is a row of `material_tag` (`material_id` as the uid of the material, `title`, `created_at`, `deleted_at`). Its uid is the uid of the material, a colon and the tag in lower case, so the same tag of the same material is the same row on every device. Taking a tag away marks `deleted_at`; writing it again clears the mark. A deleted version does not win over a live one here: the greater stamp stays. The tags of a deleted material are not read.

### Drawings on the pages

A stroke or shape drawn on a page is a row of its own: `ink` in a workspace (`material_id` as the uid of the material) and `book_ink` in the catalog of books (`book_uid`), with `page`, `data`, `created_at` and `deleted_at`. `data` is the JSON of the shape, in points of the page; the receiver keeps it as text. Its uid is random, so drawings made on two devices add up. Erasing marks `deleted_at` and undoing it clears the mark, so deletion does not win here: the greater stamp stays, and a version that loses is not kept. The drawings of a deleted material or book are not read.

### Topics with one name

At most one live topic has a given name, compared without case. When two meet, the one with the greater uid is joined into the one with the smaller: it is marked deleted with `merged_into`, and that is a change like any other. Joining on the screen writes the same. A topic joined into two others on two devices makes the three one (the destination that lost follows the one that won); topics joined into each other are replaced by one new topic whose uid is `!` followed by the smallest uid of the ring. Every device points the rows that name a joined topic (`item`, `generation_run`, `study_session`) at the topic that stayed, without recording a change.

### Logs and cursors

Each database has a **log identity** (a random id) made for its writer. A database that finds an identity made for another writer, or that is told it was replaced, takes a new one and forgets what it knew about the peers. A database made from a snapshot records where it was **born**: the log it was copied from and the position of it.

A database taken out of a backup (a workspace imported as a new one, or the planning or the collections restored) forgets its log identity and what it knew about the peers, and so compares everything with each of them again. What a peer holds in a newer version comes back: restoring a backup does not undo the changes other devices already have.

A device remembers, per peer log: `received`, the last position of that log applied here, and `seen`, the last position of its own log the peer is known to have.

## 4. Pairing

Pairing joins two devices that are side by side. The secret that proves they are meant for each other is short enough to type and never crosses the network: each side sends only a proof computed from it.

1. The device that offers pairing makes a one-time **secret** of 12 characters from the alphabet `ABCDEFGHJKLMNPQRSTUVWXYZ23456789` (60 bits), valid for 2 minutes and for at most 5 wrong proofs. The person sees it as `K7QD-M2PX-9WTF`; dashes, spaces and case do not matter when it is typed.
2. It shows the secret together with where it listens (`host:port`) and, for devices with a camera, an **offer** as a QR code: `mind-sync:1:` followed by the base64url of a canonical JSON object with the fields, in this order and without spaces: `v` (1), `a` (`host:port`), `f` (fingerprint), `s` (secret), `d` (device id), `n` (display name), `e` (expiry, epoch milliseconds).
3. The other device either reads the offer (it then knows the fingerprint to pin) or is told the secret and the address by the person (it then learns the fingerprint from the TLS handshake). An offer is invalid (`OFFER_INVALID`) when the prefix, version, address, fingerprint or secret do not match the rules above (the secret has at least 12 characters of `A-Z a-z 0-9 _ -`), and expired (`OFFER_EXPIRED`) when `now >= e`.
4. It connects over TLS, showing its own certificate, and calls `POST /v1/pair` with `proof = base64url(HMAC-SHA256(key = secret as UTF-8, message = "mind-pair-v1|client|<serverFingerprint>|<clientFingerprint>"))`, without padding. The fingerprints are the ones of the two certificates of this very connection.
5. The offering device recomputes the proof with its own secret and the fingerprints it sees; when it matches it answers with the same computation using the role `server`. The requesting device checks that proof too before it keeps anything. A device in the middle, which shows each side a certificate of its own, cannot produce either proof without the secret.
6. Each side stores the other's device id, name and fingerprint as **paired**. Forgetting a device removes that entry; nothing else is deleted.

## 5. Transport

HTTPS over TCP with TLS 1.3. Both sides present a certificate. A connection is accepted only when the peer fingerprint is one of the paired devices, with the single exception of `POST /v1/pair`, which accepts any client and checks the proof of the secret. The system certificate chain is never used. A connection with an unknown fingerprint is closed before any request is read.

The transport is behind an interface in the app; replacing it does not change the messages below.

### Finding a paired device again

An address is only where a device was last: the router may give it another one at any time. A device listens on 47653 when that port is free and announces itself over multicast DNS (`_mind-sync._tcp`) on its real local networks, never on a VPN, container or virtual machine interface. To reach a paired device, the one that starts tries where it saw it announce itself, the address it last reached it at and that host on 47653; when none answers it searches the network again, and it keeps searching while a paired device is not visible. The address of a request from a paired device replaces the stored host (the stored port is kept), and an exchange that device asked for counts as one here too. Each screen of devices shows the device's own address and port, which can be typed on the other one when multicast does not get through.

## 6. Messages

All bodies are JSON (UTF-8) unless stated. Errors are `{ "code": "...", "message": "..." }`. A **log head** is `{ logId, writer, lastSeq, born? }`, with `born` as `{ logId, seq }`.

| Request                                                             | Response                                                                                |
| ------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `POST /v1/pair` `{ proof, deviceId, name, certFingerprint, port? }` | `{ deviceId, name, proof }`                                                             |
| `GET /v1/hello`                                                     | `{ protocol: 14, deviceId, name, appVersion, nowMs }`                                    |
| `GET /v1/workspaces`                                                | `[{ syncId, name, schemaRevision, log: <log head>, sinceMs }]`: every workspace of the device, and `planning`, `collections` and `acervo` if there are any; `sinceMs` is when the workspace appeared on that device (`0` for the three) |
| `POST /v1/deletions` `{ deleted: { <syncId>: <ms> } }`             | the same shape: the workspaces deleted on the receiver, after it applied the caller's (section 8) |
| `POST /v1/workspaces/{syncId}/changes` `{ reader, since, nowMs }`   | a batch: the changes after `since`, or the whole content if `null`; `reader` asks       |
| `POST /v1/workspaces/{syncId}/result` `{ logId, upTo, applied, message?, items? }` | `202`; whether the caller applied what it read up to `upTo`; `logId` is the caller's log |
| `POST /v1/workspaces/{syncId}/snapshots` `{ nowMs }`                | manifest, see 7                                                                         |
| `GET /v1/snapshots/{snapshotId}`                                    | the database bytes (`application/octet-stream`)                                         |
| `GET /v1/workspaces/{syncId}/files/{hash}?from=N`                   | the bytes of the picture or original with that hash, from byte `N` (0 when absent) to the end; `FILE_MISSING` (404) when the device does not have it |
| `POST /v1/workspaces/{syncId}/pull-request` `{ port }`              | `202`; the receiver then runs an exchange with the caller                               |

`reader` is the log head of who asks. A `pull-request` may name a workspace the receiver does not have yet: it only asks for an exchange. Snapshots exist only for workspaces, and files for workspaces and for the catalog of books. A device that has no planning (or collections, or catalog), or cannot write the one it has, leaves it out of the list.

Error codes: `PROTOCOL_VERSION`, `NOT_PAIRED`, `SYNC_OFF`, `PAIR_REFUSED`, `SCHEMA_NEWER`, `SCHEMA_DIFFERENT`, `CLOCK_SKEW`, `SAME_WRITER`, `EXCHANGE_INCOMPLETE`, `WRITER_ACTIVE`, `SNAPSHOT_GONE`, `HASH_MISMATCH`, `FOLDER_NOT_CLAIMED`, `OFFER_INVALID`, `OFFER_EXPIRED`, `FILE_MISSING`.

A batch answered to `changes` leaves out the changes written by `reader.writer`. A request for the changes after `since` also tells the answering device that the reader has everything up to there. `port` is where the caller's own server listens; the receiver combines it with the address the request came from to connect back. In `pair` it is optional (absent when the caller's server is not running); in `pull-request` it is required and `0` means "unknown", in which case the receiver does nothing.

`items` of `result` is `{ kinds: [{ kind, count, names: [{ name, effect? }], subjects }], replaced }`: what the caller changed, for the history the answering device keeps. It carries no information the exchange depends on.

### Clocks

The order of section 3 trusts the clocks, so they are checked, with a tolerance of 5 minutes:

- the caller compares `nowMs` of `hello` with its own clock, and a device asked for `changes` or a snapshot compares the `nowMs` of the request; beyond the tolerance the answer is `CLOCK_SKEW` and nothing is exchanged;
- a batch or a snapshot with a stamp more than the tolerance ahead of the receiver's clock is refused (`CLOCK_SKEW`) before anything is applied;
- once a device found its clock to agree with another's, it brings the stamps of its own database that are more than the tolerance ahead down to now: they were written while its date was wrong. Because such stamps are never accepted elsewhere, no device holds a different version of them.

## 7. Snapshot and manifest

- The snapshot is a consistent copy of `workspace.db` taken while the app keeps running (`VACUUM INTO` a temporary file). It is kept for 5 minutes under a `snapshotId` and then discarded.
- The manifest: `{ snapshotId, syncId, name, schemaRevision, writer, dbSize, dbSha256, files: [{ hash, ext, size }] }`. `writer` is the writer of the database the copy was taken from; `dbSha256` is the SHA-256 of the database bytes in lowercase hexadecimal. `files` lists the files in `files/images/` that the database references, named `<hash>.<ext>`.
- Image files are fetched only when missing locally and verified against their hash before they are stored.

### Original files of the materials

- A material row carries `file_sha256` (the SHA-256 of its original, lowercase hexadecimal) and `file_size` (bytes), both empty until the device that has the file computes them; then they are a change like any other. A device keeps, for itself only, the hash it computed of each of its originals, by path, size and modification time.
- `stored_path` names the place of the original inside the workspace folder. A device writes or deletes there only when the path has the shape `files/<folder>/<name>` (the folder of letters, digits, `_` and `-`, up to 64) or `files/<name>`, never `files/images`, `files/.incoming`, `.` or `..`, and no other separator (the vectors `originalPaths`).
- After an exchange of a workspace, a device lists the live materials with a hash whose original is not there, has another size or another hash, and fetches them one at a time with `files/{hash}`, from the device of the exchange first and then from the other paired devices it sees. The bytes go to `files/.incoming/<hash>.part`; when a connection falls, the next request asks `from` the length already there, of any device. When the part has the size and the hash of the row it replaces the file at `stored_path` in one step; otherwise it is thrown away.
- A device answers `files/{hash}` with the original of a live material of that hash only while its own file is known to be that version (its hash was computed or checked there and size and date did not change); otherwise with the picture of that hash, or `FILE_MISSING`.
- A file larger than 200 MB is fetched only when the person asks for it; none is fetched when it would leave less than 1 GB free. Deleting a material deletes its original on every device once the deletion is applied.

### Books and covers

- `files/{hash}` under the sync id `acervo` answers with the file of a book of that content, only while the file is the one the device last read (size and date did not change); otherwise with the picture of a cover of that hash, or `FILE_MISSING`.
- A device fetches the covers it lacks after an exchange; it keeps one only when its hash matches.
- A book file comes **only when the person asked for it**, whatever its size, and the request is kept until it arrives or is cancelled. The download goes to a part that is resumed with `from`, from any paired device, and becomes a new file only when its size and hash match; none is fetched when it would leave less than 1 GB free.
- A device only ever deletes a book file that the app itself made (downloaded or added), and only while it is unchanged.

## 8. Exchange procedure

The device that starts an exchange (by the button, or when a paired device shows up) calls `hello`, checks the protocol and the clock, then exchanges the **deletions**: it sends `POST /v1/deletions` with the workspaces deleted on it and the peer answers with its own, each side applying the other's first. A deletion stamped at or after the moment a workspace appeared on a device (its `sinceMs` there) deletes it on that device, which first keeps a backup of it in `deleted-workspaces/` of its data folder (a workspace whose backup fails stays); the deletions are kept and passed on, and a workspace back on a device after its deletion (a backup imported) drops it. Then it calls `GET /v1/workspaces` and, for each workspace (every workspace goes to every paired device, nothing is chosen):

- **It does not have the workspace and deleted it after the peer had it since `sinceMs`**: nothing; the peer deletes it when it reads the deletion.

- **It does not have the workspace**: it creates a snapshot, downloads it and its files, applies it (section 9) and sends `result` with the position the copy was born at.
- **It has it**:
  1. The two schema revisions must be equal (`SCHEMA_DIFFERENT`) and the two writers different (`SAME_WRITER`).
  2. It picks where to read from: the `received` it holds for the peer's log, unless that is ahead of the peer's `lastSeq`; with nothing received yet from a peer born from this log, the position of the birth. Otherwise there is no position and it **compares the whole content**: it downloads a snapshot and reads all its rows as a batch with `since: null`.
  3. With a position, it calls `changes`.
  4. It fetches the image files the batch refers to and does not have, merges the batch (section 9) and, when the batch had anything, sends `result`.
  5. When it holds changes the peer is not known to have, or the whole content was compared, it sends `pull-request`; the peer then runs this procedure in the other direction. A device that has nothing to tell sends none, so the two do not loop.

**A workspace of the device that the peer did not list** makes it send one `pull-request`; the peer then runs this procedure and copies it.

**The planning, the collections and the catalog of books** are exchanged with every paired device while synchronization is on, each on its own. When the peer lists `planning` (or `collections`, or `acervo`), the same steps apply, except that there is never a snapshot: the whole content is `changes` with `since: null`, and a device without one makes it first. When the peer lists none and the device that starts has one, it only sends `pull-request`.

Exchanges with more than two devices need nothing else: a change keeps its stamp and writer wherever it goes and takes a new `seq` there, so it is passed on, and is not sent back to who wrote it.

## 9. Applying

### A batch

A batch is applied in one transaction, through the same connection and lock as the app's own writes, and either whole or not at all:

1. When a row of the batch differs from one the database already has, a copy of the database is first kept in `sync-backups/` (inside the workspace, or in the data folder for the planning, the collections and the catalog; the 5 newest of each stay). Without the copy nothing is applied.
2. The stamp of this database moves up to the greatest stamp received.
3. Rows are written following section 3, topics first. A row that points at a row not yet there waits for it. If some row can never be written, nothing is applied (`EXCHANGE_INCOMPLETE`), the reader sends `result` with `applied: false` and the next exchange with that peer compares the whole content.
4. `received` for the peer's log becomes `upTo`. A row applied is recorded in this log with a new `seq` and the stamp and writer it came with.

Applying a batch again changes nothing.

### A whole copy

A device that did not have the workspace puts the snapshot in its place; it must, in order, and leave the workspace unchanged if any step fails:

1. Check that the data folder is claimed by the app (`FOLDER_NOT_CLAIMED`).
2. Write the bytes to a temporary file in the workspace folder and verify `dbSha256` (`HASH_MISMATCH`).
3. Run `PRAGMA integrity_check` on it; check its schema revision (`SCHEMA_NEWER`, `SCHEMA_DIFFERENT`), its workspace id (`HASH_MISMATCH`) and its stamps (`CLOCK_SKEW`). The same checks apply to a snapshot read to compare the whole content.
4. Give the copy a log identity of its own, born at the position of the log it came from.
5. Take the write lock of the current `workspace.db` (`WRITER_ACTIVE`), copy it to `sync-backups/` and replace it with the temporary file by an atomic rename.

### Deleted text

Once every device a workspace goes to is known to have the deletion of a material or of a chat message (its `seen` reaches that change), a device may empty the text of the material's chunks and the question, answer and citations of the message. The rows stay and no change is recorded: deletion wins, so none of them is read again.

### A restored version

A version that lost a conflict is kept on the device that met it (the 100 newest of each kind). Bringing it back is local, not a message: the version is written as a new change of this device, stamped now, so it wins everywhere after the next exchange, and the row that was valid is set aside in its place. It happens in one transaction after a copy of the database is kept, and it is refused, changing nothing, when the row was deleted, when what it belongs to (topic, folder, subject, lane…) is deleted or missing, or when its name is now another live row's name.

## 10. Versioning

`protocol` is `13`; version 13 adds the history of the cards (`task_event`), and a device of version 12 is refused until it is updated; version 12 adds the time of reading the books (`book_session`), and a device of version 11 is refused until it is updated; version 11 adds the formats of the books (`book_format`, `book_position`, `format` in `book_copy`), and a device of version 10 is refused until it is updated; version 10 adds the read marks (`reader.read.*` and `book_read`); version 9 adds the name and the archiving of a workspace; version 8 adds the identifiers of the cards (`subject.prefix`, `task.number` and `task.former_numbers`); version 7 adds the drawings on the pages (`ink` and `book_ink`); version 6 adds the catalog of books (the sync id `acervo`, its rows, covers and files); version 5 added the original files of the materials (`file_sha256`, `file_size`, `from` and `FILE_MISSING`); version 4 sends every workspace to every paired device and added `POST /v1/deletions` and `sinceMs`; version 3 added the collections, which a device of version 2 does not list or ask for. A device does not exchange with one that answers another number in `hello`, and a request it cannot read is answered `PROTOCOL_VERSION`. New optional fields may be added to messages; receivers ignore fields they do not know. Version 1, which exchanged whole databases ordered by version vectors, is not spoken any more.

## 11. Test vectors

`fixtures/sync/vectors.json` holds: `sha256` (snapshot hashing), `pairingProofs` (the client and server proofs for a secret and two fingerprints), `offers` (valid pairing offers with their exact text), `invalidOffers` (with the expected error), `errorCodes` and `originalPaths` (paths that may and may not be written as the place of an original). The file is static: change it only together with this document and bump the protocol version when a rule changes. The rules of section 3 are proven by tests over real databases, not by these vectors.
