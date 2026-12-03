# Research: Message Service Rebuild (message-next)

Each entry is a decision the rebuild relies on. Entries marked **open** carry a default that is used until it is
confirmed. The legacy `services/message` is read-only reference material.

## R1. Same layering as profile, two contexts in one core

**Decision**: Four Maven modules (`message-core`, `message-infrastructure`, `message-presentation`, `message-start`),
artifact names and the root package `com.minewaku.chatter.message` final from day one, so the swap with the legacy
service is a directory rename. Core holds two contexts, each with `api` and `internal`:

- `guild`: guild, channel, member, invite. Few writes, many reads by id, needs transactions. Stored in Postgres.
- `message`: messages and their attachments. Append-heavy, read as time ranges of one channel. Stored in ScyllaDB.

Ids used by both (`UserId`, `GuildId`, `ChannelId`, `ImageId`) live in `shared.model`.

**Rationale**: only the message context is write-heavy; the guild context has the profile's workload. Keeping one
layering for both keeps the structure rules (ArchUnit) of profile usable. The `api`/`internal` split is the seam along
which the two contexts can become two services later.

**Alternatives**: event sourcing or full CQRS (machinery without a concrete need); one service per context now
(premature: sending a message needs membership on every call).

## R2. Models are immutable records without framework types

**Decision**: every model is a `record` of value objects, validated in its compact constructor, with no Spring Data
annotations and no domain-event lists. Writes are one statement per operation in the adapters (as
`JdbcProfileRepository`), never load-modify-save with `@Version`.

**Rationale**: fixes the legacy defects found in review: `Invite.isNew()` always true, `uses` never incremented,
NPEs in `Invite.createNew` and `Guild.updateInfo`, validation only on update, framework annotations in the domain.

## R3. A message is written once, with its attachments

**Decision**: the API is *attachments first, message second*. Files are uploaded before the message exists; the send
request names the uploaded attachment ids and the message is written once, already holding them. A message with
attachments and no text is valid.

**Rationale**: with message-first (the legacy flow) a half-built message is visible to everyone, every reader must know
about the incomplete state, an upload failure leaves a sent message without its files, and each message with files
costs two Scylla writes, a read and two fan-outs. "The message shows at once" is a client concern: the client starts
uploads when files are picked and shows a local "sending" bubble until the send request succeeds.

**Consequences for clients**: messages are ordered by when the server receives the send request, so the client keeps
one send queue per channel. A `nonce` matches the local bubble to the real message and makes the send idempotent (R7).

## R4. Upload workflow: presigned PUT to R2 plus a ledger of unreferenced keys

**Decision**:

```
1. POST /channels/{channelId}/attachments  {files:[{name, contentType, size}]}   (at most 10)
   membership check, INSERT one ledger row PENDING per file, sign one presigned PUT per file
2. client PUTs each file straight to R2, at messages/{channelId}/{attachmentId}
3. POST /attachments/{attachmentId}/complete   (per file, right after its PUT)
   read the first bytes from R2: the file exists, its real size, image format and dimensions
   PENDING -> UPLOADED, the verified metadata stored on the row
4. POST /channels/{channelId}/messages  {content, attachmentIds, nonce}
   a. claim: UPLOADED -> CLAIMED(messageId), one conditional UPDATE in a transaction, all or nothing
   b. write the message to Scylla, holding the attachment metadata
   c. delete the CLAIMED rows whose ticket is closed: the files now belong to the message
   d. publish MessageCreated
```

The ledger holds only keys that are **not** referenced by a message: uploads in progress and keys waiting to be
deleted (the convention of profile's `pending_upload`). A referenced key has no row once its ticket is closed. The ledger therefore stays small
whatever the number of attachments in the system, and no reference count is needed.

**Rationale against the legacy flow (Cloudinary)**: the legacy flow created the message first, took three outbox/Kafka
hops and a provider `rename` before a file was permanent, read and rewrote the Scylla row per batch of files, kept
references in two places (Scylla and `asset.ref_count`), never released the files of a deleted message, and relied on
Cloudinary's auto-deleting `temp` folder for orphans, which also deleted files whose pipeline ran late. R2 has no rename
(a move is copy plus delete), so keys are final from the start and the ledger state, not a folder, says whether a key
is alive.

**Why `complete` is a separate step**: the send path is the hottest write path. With `complete` apart, sending touches
only Postgres and Scylla and never calls R2. The client hides the extra request by uploading while the user types.

## R5. Failures always err towards keeping a file

**Decision**: the ledger is the truth about files, the Scylla message is the truth about references. Every change that
spans both stores writes the ledger first and is reconciled against the message:

- a ledger row exists before the presigned URL is returned, so every object that can exist has a row and the bucket is
  never listed to find orphans;
- send: claim (ledger) before the Scylla write;
- delete: a `RELEASING` row (ledger) before the Scylla delete;
- a file is destroyed only after the sweeper has looked at the message itself.

A crash anywhere leaves at worst a file alive for one grace period; it never leaves a message pointing at a deleted file.

**Sweeper** (one job, rows due by `delete_after`, `FOR UPDATE SKIP LOCKED`):

| State | Action when due |
|---|---|
| `PENDING`, `UPLOADED` | expired: delete object, delete row |
| `CLAIMED` | message exists and holds the attachment: delete row (step 4c was missed). Otherwise: delete object, delete row |
| `RELEASING` | message exists and still holds it: delete row, keep the file. Otherwise: delete object, delete row |
| `DISCARDED` | delete object, delete row |

A failed storage or Scylla call postpones the row (`delete_after += retry delay`) so it neither gets lost nor blocks
the rows behind it.

**Constraint**: the claim grace must be far longer than the longest send request (Scylla write timeout), otherwise the
sweeper could judge an in-flight send as failed.

**Tickets cannot be revoked**: a presigned PUT works until it expires whatever the ledger says, and R2 checks the
signature when the request starts, so an upload begun just before the expiry can still land after it. `If-None-Match:
*` only stops it while the object exists. If the file is deleted while the ticket can still deliver one, the client can
upload again and leave an object no row knows about. So every row carries `ticket_closed_at = expires_at + grace` from
the ticket request, never changed, and no row is due, or removed, before it: a refused file stays `DISCARDED` until
then, a claim, a release and a postponed row are due no earlier, and step 4c leaves a row whose ticket is still open
for the sweeper, which finds the message holding the file and removes only the row. A missing row therefore always
means a closed ticket, which is what makes a `RELEASING` row inserted without one safe.

## R6. Attachments live inside the message row

**Decision**: the Scylla `message` row holds `attachments list<frozen<attachment>>` with id, file name, content type,
size, width and height. There is no permanent attachment table. The storage key is derived from `channelId` and
`attachmentId`, so no path or URL is stored.

**Rationale**: reading history is one partition read with no join (Scylla has none); message and attachments are written
atomically in one row; an attachment has no life of its own (no dedup, no sharing between messages); one source of truth.

**Trade-offs accepted**: no query by attachment (gallery, per-user quota); removing one file in an edit rewrites the
list; taking down a file by id does not find its message. When a feature needs queries by file, add a denormalised
Scylla table (`media_by_channel`) written in the same logged batch as the message, not a Postgres table.

## R7. Send idempotency by client nonce

**Decision**: the send request carries a client `nonce` (required when attachments are sent, at most 64 characters).
`(channelId, authorId, nonce)` is reserved with a short TTL (Redis `SET NX`) and maps to the message id. A retry gets
the same id; a claim by the same message id succeeds again, so the retry completes the first attempt instead of
failing on already-claimed attachments. A retry that finds the message already written returns it unchanged.

## R8. Ids

**Decision**: `MessageId` is a positive `long` in Snowflake layout: 41 bits of milliseconds since 2026-01-01T00:00Z,
10 bits of worker id, 12 bits of sequence (`SnowflakeIds`). The id is the clustering and paging key and carries the
send time, so the time is not stored again. Each running instance needs its own `message.ids.worker-id` (0–1023).
`AttachmentId` and `ImageId` are UUIDv7, as in profile. Guild, channel and user ids are positive `long`. Every id
travels as a string in JSON: a 64-bit id does not fit in a JavaScript number.

## R9. Scylla bucketing

**Decision**: the partition is `(channel_id, bucket)`; `bucket = floor(epochMillis / 10 days)` of the time inside the
message id, in UTC (the legacy `BucketHelper` used the server time zone, so a change of zone moved messages). Ten-day
buckets follow the Discord layout; revisit the span once the load of a busy channel is measured.

## R11. Deleted channels are purged by a queue

**Decision**: deleting a channel (guild context, not built yet) calls `RequestChannelPurgeUseCase` inside the same
transaction, which writes a `channel_purge` row due one grace period later. A scheduled job then deletes, in this
order: every stored file under `messages/{channelId}/`, the ledger rows of the channel, the message partitions from the
channel's creation to now, and the purge row last. Every step is safe to repeat; a failure postpones the row. While a
ledger row of the channel has a `ticket_closed_at` still ahead, the purge is postponed to it instead, so no ticket
issued just before the deletion can upload into a purged prefix.

**Rationale**: a channel is gone for good, so no message can reference its files any more and the prefix delete is
safe. The grace lets sends that passed the membership check just before the deletion finish first. Writing the row in
the deletion's transaction means a crash cannot lose the purge.

## R12. Editing a message

**Decision**: an edit can change the text and drop attachments, never add one (`EditMessageUseCase`). A dropped file is
released exactly like a deleted message's files: a `RELEASING` row before the message is rewritten. Only the author may
edit or delete for now; roles come with the guild context.

## R13. Runtime layout

| Piece | Where |
|---|---|
| Service | port 5004, application name `message` (the gateway routes `lb://MESSAGE`) |
| Postgres | shared `chatter` database, schema `message`, Flyway `V1__create_guild`, `V2__create_attachment_upload` |
| ScyllaDB | `infrastructure/components/scylladb`, container `message-scylladb-chatter`, host port 9046 (9042 + 4), keyspace `message`; the service creates its tables at start-up |
| Redis | the shared instance, keys `message:nonce:*`; account from Vault `secret/message` |
| Kafka | topic `message.message.v1`, key = channel id, header `eventType` = `MessageCreated`, `MessageEdited` or `MessageDeleted` |
| R2 | the shared bucket from Vault `secret/common/storage`, keys `messages/{channelId}/{attachmentId}` |
| Gateway | `/api/v*/channels/**` and `/api/v*/attachments/**` added to the existing `MESSAGE` routes |

Membership is read straight from the guild context's tables (`channel` joined to `member`) by
`JdbcChannelMembership`, one indexed lookup per call; a cache can be added once the guild context announces membership
changes.

## R10. Defaults still to confirm

| Item | Default |
|---|---|
| `PENDING` ticket lifetime | 15 minutes |
| `UPLOADED` lifetime (time to send after completing) | 6 hours |
| Grace for slow uploads and for `CLAIMED`/`RELEASING` | 10 minutes |
| Largest file | 25 MB |
| Files per message | 10 |
| Who may delete a message | its author (roles later) |
| Member fields | `joinedAt` only |
| Invite without expiry | allowed (`expiresAt` null) |
