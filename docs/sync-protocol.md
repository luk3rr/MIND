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

1. The device that offers pairing creates a one-time **secret** (at least 16 random bytes, base64url), valid for 2 minutes and for at most 5 failed attempts.
2. It shows an **offer** as a QR code and as copyable text: `mind-sync:1:` followed by the base64url of a canonical JSON object with the fields, in this order and without spaces: `v` (1), `a` (`host:port`), `f` (fingerprint), `s` (secret), `d` (device id), `n` (display name), `e` (expiry, epoch milliseconds).
3. The other device reads the offer. It is invalid (`OFFER_INVALID`) when the prefix, version, address, fingerprint or secret do not match the rules above, and expired (`OFFER_EXPIRED`) when `now >= e`.
4. It connects to `a` over TLS and accepts only a certificate whose fingerprint is `f`, then calls `POST /v1/pair`. Both users compare the displayed fingerprint.
5. Each side stores the other's device id, name and fingerprint as **paired**. Forgetting a device removes that entry; nothing else is deleted.

## 5. Transport

HTTPS over TCP with TLS 1.3. Both sides present a certificate. A connection is accepted only when the peer fingerprint is one of the paired devices, with the single exception of `POST /v1/pair`, which accepts any client and checks the secret. The system certificate chain is never used. A connection with an unknown fingerprint is closed before any request is read.

The transport is behind an interface in the app; replacing it does not change the messages below.

## 6. Messages

All bodies are JSON (UTF-8) unless stated. Errors are `{ "code": "...", "message": "..." }`.

| Request                                                       | Response                                                                                   |
| ------------------------------------------------------------- | ------------------------------------------------------------------------------------------ |
| `POST /v1/pair` `{ secret, deviceId, name, certFingerprint }` | `{ deviceId, name }`                                                                       |
| `GET /v1/hello`                                               | `{ protocol: 1, deviceId, name, appVersion }`                                              |
| `GET /v1/workspaces`                                          | `[{ syncId, name, schemaRevision, vector }]`, only the workspaces turned on for the caller |
| `POST /v1/workspaces/{syncId}/snapshots`                      | manifest, see 7                                                                            |
| `GET /v1/snapshots/{snapshotId}`                              | the database bytes (`application/octet-stream`)                                            |
| `GET /v1/workspaces/{syncId}/files/{hash}`                    | the file bytes                                                                             |
| `POST /v1/workspaces/{syncId}/pull-request` `{ vector }`      | `202`; the receiver pulls when the vector is newer than its own                            |

Error codes: `PROTOCOL_VERSION`, `NOT_PAIRED`, `SYNC_OFF`, `PAIR_REFUSED`, `SCHEMA_NEWER`, `WRITER_ACTIVE`, `SNAPSHOT_GONE`, `HASH_MISMATCH`, `FOLDER_NOT_CLAIMED`, `OFFER_INVALID`, `OFFER_EXPIRED`.

`port` is where the caller's own server listens; the receiver combines it with the address the request came from to connect back. In `pair` it is optional (absent when the caller's server is not running); in `pull-request` it is required and `0` means "unknown", in which case the receiver does nothing.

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
4. Copy the current `workspace.db` to `sync-backups/` inside the workspace.
5. Replace `workspace.db` with the temporary file by an atomic rename.

## 10. Versioning

`protocol` is `1`. A device that receives a request for a different protocol answers `PROTOCOL_VERSION`. New optional fields may be added to messages; receivers ignore fields they do not know.

## 11. Test vectors

`fixtures/sync/vectors.json` holds: `compare` (vector comparison), `merge`, `bump`, `sha256` (snapshot hashing), `offers` (valid pairing offers with their exact text) and `invalidOffers` (with the expected error). The file is static: change it only together with this document and bump the protocol version when a rule changes.
