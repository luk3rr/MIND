# MIND LAN sync protocol, version 1

This document is the contract of the local-network synchronization between MIND devices. It is neutral: any implementation that follows the rules and passes the test vectors in `fixtures/sync/vectors.json` interoperates. The vectors are a static JSON file, written once and independent of any implementation; the Kotlin tests read them as they are.

## 1. Scope and goals

- Two or more devices that belong to the same person exchange the study data of a workspace over the local network, with both apps open.
- The unit of exchange is a **snapshot** of one workspace database plus the image files it references, identified by hash.
- Never exchanged: the AI provider key, the consent record, the device settings, the cost ledger and the model prices. They live in the device-local `app.db` and in the system secret store, and the snapshot contains only `workspace.db`.
- No cloud, no accounts. The protocol is only offered while the user has turned synchronization on.

## 2. Identities

- **Device id**: a random UUID created once per installation.
- **Certificate**: a self-signed certificate per device. The **fingerprint** is the SHA-256 of the DER certificate in lowercase hexadecimal (64 characters).
- **Workspace sync id**: a UUID stored in the `meta` table of `workspace.db` under `sync.workspace_id`, created when synchronization is first turned on for the workspace. It identifies the workspace on every device; the integer id of `app.db` is local.

## 3. Version vector

A version vector is a JSON object that maps a device id to a non-negative integer counter. A missing device counts as zero. It is stored in the `meta` table of `workspace.db` under `sync.vector`, so it travels inside the snapshot and changes in the same transaction as the data it describes.

- **Bump**: every write the app makes to the workspace increments the counter of the writing device by one, in the same transaction.
- **Compare** `(local, remote)`, over the union of device ids:
  - `equal`: every counter is equal.
  - `local_newer`: every local counter is greater than or equal to the remote one, and at least one is greater.
  - `remote_newer`: the mirror case.
  - `conflict`: each side is greater on at least one device.
- **Merge**: the maximum of each counter.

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

## 6. Messages

All bodies are JSON (UTF-8) unless stated. Errors are `{ "code": "...", "message": "..." }`.

| Request                                                             | Response                                                                                   |
| ------------------------------------------------------------------- | ------------------------------------------------------------------------------------------ |
| `POST /v1/pair` `{ proof, deviceId, name, certFingerprint, port? }` | `{ deviceId, name, proof }`                                                                |
| `GET /v1/hello`                                                     | `{ protocol: 1, deviceId, name, appVersion }`                                              |
| `GET /v1/workspaces`                                                | `[{ syncId, name, schemaRevision, vector }]`, only the workspaces turned on for the caller |
| `POST /v1/workspaces/{syncId}/snapshots`                            | manifest, see 7                                                                            |
| `GET /v1/snapshots/{snapshotId}`                                    | the database bytes (`application/octet-stream`)                                            |
| `GET /v1/workspaces/{syncId}/files/{hash}`                          | the file bytes                                                                             |
| `POST /v1/workspaces/{syncId}/pull-request` `{ vector }`            | `202`; the receiver pulls when the vector is newer than its own                            |

Error codes: `PROTOCOL_VERSION`, `NOT_PAIRED`, `SYNC_OFF`, `PAIR_REFUSED`, `SCHEMA_NEWER`, `WRITER_ACTIVE`, `SNAPSHOT_GONE`, `HASH_MISMATCH`, `FOLDER_NOT_CLAIMED`, `OFFER_INVALID`, `OFFER_EXPIRED`.

`summary` is optional, `{ cards, questions, attempts }` counted from the workspace, so the person can compare two versions in a conflict; a device that does not send it stays compatible and the screen falls back to the number of changes registered. `port` is where the caller's own server listens; the receiver combines it with the address the request came from to connect back. In `pair` it is optional (absent when the caller's server is not running); in `pull-request` it is required and `0` means "unknown", in which case the receiver does nothing.

## 7. Snapshot and manifest

- The snapshot is a consistent copy of `workspace.db` taken while the app keeps running (`VACUUM INTO` a temporary file). It is kept for 5 minutes under a `snapshotId` and then discarded.
- The manifest: `{ snapshotId, syncId, name, schemaRevision, vector, dbSize, dbSha256, files: [{ hash, ext, size }] }`. `dbSha256` is the SHA-256 of the database bytes in lowercase hexadecimal. `files` lists the files in `files/images/` that the database references, named `<hash>.<ext>`.
- Image files are fetched only when missing locally and verified against their hash before they are stored.

## 8. Exchange procedure

The device that starts the exchange (by the manual button or automatically when a paired device is online) does, for each workspace turned on for both sides:

1. `GET /v1/workspaces` and compare the remote vector with the local one.
2. `equal`: nothing to do.
3. `remote_newer`: create a snapshot, download it and the missing files, then **apply** it (section 9).
4. `local_newer`: send `pull-request` with the local vector; the other device then does step 3 against this one.
5. `conflict`: apply nothing. Record a pending conflict. When the user chooses **keep remote**, do step 3; when the user chooses **keep local**, the vector becomes the merge of both and a `pull-request` is sent. Either way the discarded version is kept as a local safety copy.

## 9. Applying a snapshot

The receiver must, in order, and leave the workspace unchanged if any step fails:

1. Check that the data folder is claimed by the app and that no other writer holds the workspace lock (`FOLDER_NOT_CLAIMED`, `WRITER_ACTIVE`).
2. Write the bytes to a temporary file in the workspace folder and verify `dbSha256` (`HASH_MISMATCH`).
3. Run `PRAGMA integrity_check` on it and read its schema revision. Newer than the app knows: refuse (`SCHEMA_NEWER`). Older: migrate it with the app migrations first.
4. Copy the current `workspace.db` to `sync-backups/` inside the workspace and delete the oldest copies beyond the 5 newest.
5. Replace `workspace.db` with the temporary file by an atomic rename.

## 10. Versioning

`protocol` is `1`. A device that receives a request for a different protocol answers `PROTOCOL_VERSION`. New optional fields may be added to messages; receivers ignore fields they do not know.

## 11. Test vectors

`fixtures/sync/vectors.json` holds: `compare` (vector comparison), `merge`, `bump`, `sha256` (snapshot hashing), `pairingProofs` (the client and server proofs for a secret and two fingerprints), `offers` (valid pairing offers with their exact text) and `invalidOffers` (with the expected error). The file is static: change it only together with this document and bump the protocol version when a rule changes.
