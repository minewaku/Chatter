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

A crash anywhere leaves at worst a file alive until its ticket is closed (`ticket_closed_at`, the ticket's expiry plus
grace), which can be longer than one grace period; it never leaves a message pointing at a deleted file.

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
edit; the author or the guild owner may delete (R14).

## R13. Runtime layout

| Piece | Where |
|---|---|
| Service | port 5004, application name `message` (the gateway routes `lb://MESSAGE`) |
| Postgres | shared `chatter` database, schema `message`, Flyway `V1__create_guild`, `V2__create_attachment_upload` |
| ScyllaDB | `infrastructure/components/scylladb`, container `message-scylladb-chatter`, host port 9046 (9042 + 4), keyspace `message`, tables `message` and `channel_bucket`; the service creates its tables at start-up |
| Redis | the shared instance, keys `message:nonce:*`; account from Vault `secret/message` |
| Kafka | topic `message.message.v1`, key = channel id, header `eventType` = `MessageCreated`, `MessageEdited` or `MessageDeleted` |
| R2 | the shared bucket from Vault `secret/common/storage`, keys `messages/{channelId}/{attachmentId}` |
| Gateway | `/api/v*/channels/**` and `/api/v*/attachments/**` added to the existing `MESSAGE` routes |

Membership is read from the guild context's tables (`channel` joined to `member`) by `JdbcChannelMembership`, one
indexed lookup per call, with a cache in front (R19).

## R14. Two roles: owner and member

**Decision**: a guild has exactly one owner (`guild.owner_id`, also a `member` row) and members; there are no other
roles, no per-channel permissions and no private channels. A member can read and post in every channel of the guild.
Every permission check goes through one policy in the guild context, so adding a fixed admin role later is a migration
plus a change to that policy.

| Action | Owner | Member |
|---|---|---|
| Read, post, edit and delete own messages | yes | yes |
| Delete another member's message | yes | no |
| Create, rename or delete a channel | yes | no |
| Edit the guild's name, description or icon; delete the guild | yes | no |
| Create or revoke an invite | yes | no |
| Kick, ban or unban a member | yes | no |
| Leave the guild | no (see below) | yes |

- **Deleting another's message** takes the same path as an author's delete: same event, same file release; nothing
  records who deleted it. Editing stays the author's alone.
- **Kick** deletes the `member` row; the user may join again with any valid invite.
- **Ban** deletes the `member` row and writes `ban(guild_id, user_id, banned_at, reason)` in one transaction; `reason`
  is optional free text. Joining by invite fails with 403 while a ban row exists. A user can be banned while not a
  member, so a ban also stops a first join. **Unban** deletes the ban row only; the user must join again by invite.
  The banned user's messages are kept.
- Nobody can kick or ban the owner, and the owner cannot kick or ban itself.
- **The owner cannot leave directly**: it either transfers ownership to another current member (who becomes the owner;
  the old owner stays a plain member and may then leave) or deletes the guild. Deleting the guild requests a purge
  (R11) for every one of its channels in the same transaction.
- Kick, ban and channel or guild deletion must also stop realtime delivery to the users who lost access; this is a
  requirement on the realtime design, which is not built yet.
- Limits on guilds per user or channels per guild: none for now.

**Rationale**: membership of a guild is a yes/no question, so the send and read checks stay one indexed lookup and
realtime fan-out is "every online member of the guild", with no per-user, per-channel filtering. Discord-style custom
roles with channel overrides would make both the membership cache and the fan-out compute permissions per user per
channel, which this project does not need. Kick alone does not keep anyone out, because invite codes get passed on;
ban does.

## R15. Reading history

**Decision**: `GET .../messages` returns one page, newest first, anchored on at most one of `before`, `after` or
`around` (message ids); `limit` is 1–100, default 50. `around` is built in core from `readAfter` (half the page), the
anchor itself if it still exists, and `readBefore` filling the rest. Members only, through the same check as sending.

A Scylla table indexes the buckets that ever held a message of a channel:

```sql
CREATE TABLE channel_bucket (channel_id bigint, bucket int, PRIMARY KEY (channel_id, bucket))
    WITH CLUSTERING ORDER BY (bucket DESC);
```

- Writing a message inserts its bucket into the index **before** the message row. A crash in between leaves an empty
  bucket indexed (one wasted read), never a message history cannot reach. Each instance remembers the last bucket it
  indexed per channel (up to 10,000 channels) and skips repeating the insert.
- Reading walks the index eight buckets at a time (`bucket <= ?` downwards for `before`, `bucket >= ? ORDER BY bucket
  ASC` for `after`) and reads only those partitions with `id < ?` or `id > ? ORDER BY id ASC`, until the page is
  full.
- A bucket stays indexed after its messages are deleted. A channel purge deletes the partitions from the channel's
  creation to now as before, then the index partition last.
- Responses carry `createdAt`, read from the id, and the attachment id; the client builds the file URL from the R2
  public URL, `messages/{channelId}/{attachmentId}`. Author names and avatars come from the profile service.

**Rationale**: without the index, a page of a quiet channel walks every ten-day bucket back to the last message, up to
36 empty reads a year. A row per bucket, rather than the legacy service's one `set<int>` per channel, lets Scylla
return only the buckets in range and in order. `after` is how a client recovers what realtime delivery missed, so
realtime can stay best effort.

## R16. Realtime: one WebSocket per client, fanned out from Kafka

**Decision**: plain WebSocket (Spring `TextWebSocketHandler`, no STOMP) with JSON frames, inside message-next as its
own package. A client opens **one** socket at `/api/v1/ws`; the server, not the client, decides what it receives:
every event of every guild the user is a member of. The gateway's two legacy routes `/api/v*/ws/guilds/**` and
`/api/v*/ws/channels/**` are replaced by that one route. First version: message and membership events only; presence
and typing come later (Redis).

### Frames

Every frame is `{"op": "...", "t": "...", "d": {...}}`; `t` is set on `DISPATCH` only. Ids are strings.

| op | Direction | `d` |
|---|---|---|
| `HELLO` | server → client, right after connecting | `{heartbeatInterval: 30000}` |
| `IDENTIFY` | client → server, within 10 s | `{token}`: the access token, the same JWT as HTTP |
| `READY` | server → client | `{userId, guildIds:[...]}` |
| `HEARTBEAT` | client → server, every `heartbeatInterval` | `{}` |
| `HEARTBEAT_ACK` | server → client | `{}` |
| `DISPATCH` | server → client | the event, named by `t` |

The token travels in `IDENTIFY` because browsers cannot set headers on a WebSocket and a token in the URL ends up in
access logs. The socket stays open after the token expires; access is then governed by membership events.

Close codes: `4001` not identified within 10 s or a frame before `IDENTIFY`, `4002` invalid token, `4003` no heartbeat
for 60 s, `4004` malformed frame, `4005` the client reads too slowly (send buffer full).

Details settled while building it: `IDENTIFY` is sent once, a second one closes with `4004`; the heartbeat clock starts
at `READY`; a client frame is at most 16 KB; the handshake path is public (no token on it) and its `Origin` passes the
same CORS check as HTTP (`message.security.cors.allowed-origins`). Timings live under `message.realtime`. Timeouts are
enforced by one reaper pass every 5 s on its own thread, so they fire up to 5 s late.

### Events (`t`)

| `t` | Sent to | Cause |
|---|---|---|
| `MESSAGE_CREATE`, `MESSAGE_UPDATE` | members of the guild | message sent or edited; full message, `MESSAGE_CREATE` also carries the sender's `nonce` so the sender can match its pending message |
| `MESSAGE_DELETE` | members of the guild | `{guildId, channelId, messageId}` |
| `CHANNEL_CREATE`, `CHANNEL_UPDATE`, `CHANNEL_DELETE` | members of the guild | channel changes |
| `GUILD_UPDATE` | members of the guild | name, description, icon or owner changed |
| `GUILD_CREATE` | the user | the user created or joined a guild; the guild is added to their sessions |
| `GUILD_DELETE` | the user | `{guildId, reason}`, reason `DELETED`, `LEFT`, `KICKED` or `BANNED`; the guild is removed from their sessions at once |
| `GUILD_MEMBER_ADD`, `GUILD_MEMBER_REMOVE` | the other members | for member lists |

Bodies: `MESSAGE_*` are the Kafka payload as is (see below). `GUILD_CREATE` is the guild as `GET /guilds/{id}` returns
it, read when the event arrives and only on an instance holding a session of that user. `GUILD_UPDATE` is the guild
without channels, `CHANNEL_CREATE`/`CHANNEL_UPDATE` the channel, both as HTTP returns them; `CHANNEL_DELETE` is
`{guildId, channelId}`; `GUILD_MEMBER_ADD` is `{guildId, userId, joinedAt, owner}`, `GUILD_MEMBER_REMOVE`
`{guildId, userId}`. `OwnershipTransferred` carries the guild after the change, so it becomes a full `GUILD_UPDATE`.

### Between instances

- Sources: the existing `message.message.v1` (gains `guildId`, and `nonce` on `MessageCreated`) and a new
  `message.guild.v1`, key = guild id, header `eventType` = `GuildCreated`, `GuildUpdated`, `GuildDeleted`,
  `ChannelCreated`, `ChannelUpdated`, `ChannelDeleted`, `MemberAdded`, `MemberRemoved` (with reason) or
  `OwnershipTransferred`.
- The payload of `message.message.v1` is the `d` sent to clients as is: a created or edited message has the shape
  history returns plus `guildId` (and `nonce` on `MessageCreated`); a deleted one is `{guildId, channelId, messageId}`.
  The fan-out serializes each frame once per event, not once per session.
- The feed checks every minute for partitions or topics that appeared since it started and reads those from their
  beginning. A feed that fails starts over at the end of every partition; what it missed meanwhile is lost, as for an
  instance that was down.
- Every instance must see every event, so the consumer does not join a consumer group: it `assign`s all partitions of
  both topics and starts at the end. Missed events are not replayed; clients recover messages with `after` (R15).
- **Guild events go through a transactional outbox** (an `outbox` table in the `message` schema, written in the same
  transaction as the change, relayed by a Debezium connector as identity-access already does). A kick or ban that
  committed must reach realtime, otherwise the removed user keeps receiving the guild until they reconnect. Message
  events stay best effort as today: a lost one is recovered with `after`.
- Each instance keeps, in memory: `sessionsByGuild` (guild → sessions) and `sessionsByUser` (user → sessions).
  Message and guild-wide events are sent to `sessionsByGuild[guildId]`; `GUILD_CREATE`/`GUILD_DELETE` update the
  user's sessions and both maps.
- **Race at `IDENTIFY`**: the session is registered in `sessionsByUser` first, membership events for that user are
  queued while the user's guilds are read from Postgres, then the snapshot is taken and the queue replayed on it. Add
  and remove are idempotent and ordered per guild (same partition), so replaying events the snapshot already contains
  ends in the right state.
- Sends go through a bounded buffer (Spring `ConcurrentWebSocketSessionDecorator`, 10 s, 512 KB); a client that
  cannot keep up is closed with `4005` rather than slowing the fan-out for everyone.

### Client duty

Reconnect with backoff (1 s, 2 s, 4 s … capped at 30 s, with jitter), wait for `HELLO`, send `IDENTIFY`, then for each
open channel call `GET .../messages?after=<newest id seen>` until a page comes back short.

**Rationale**: membership (R14) is the only access rule, so letting the server assign what a socket receives keeps
that rule in one place; with STOMP every `SUBSCRIBE` would need its own check and a kick would mean finding and
cancelling broker subscriptions. Kafka already carries the message events; reading them on every instance costs no
new infrastructure, and the tens of milliseconds it adds are not noticeable in chat. Realtime is best effort for
messages because `after` makes recovery cheap; membership events are not, because a missed removal leaks a guild.

## R17. Guild context: design to implement

Agreed and built 2026-12-05 (steps a, b, c). Permissions are R14; the routes are in contracts-http.md, section
"Guild context". The guild icon is R18.

**Data** (Postgres, schema `message`):

```sql
-- V3__create_outbox.sql, the same shape as identity-access V2 and V3 (step a)
CREATE TABLE outbox (
    id uuid PRIMARY KEY, aggregate_type text NOT NULL, aggregate_id text NOT NULL,
    event_type text NOT NULL, payload jsonb NOT NULL, occurred_at timestamptz NOT NULL);
CREATE TABLE relay_heartbeat (id integer PRIMARY KEY, beat_at timestamptz NOT NULL);
INSERT INTO relay_heartbeat (id, beat_at) VALUES (1, now());

-- V4__create_ban.sql (step c)
CREATE TABLE ban (
    guild_id   bigint      NOT NULL REFERENCES guild (id) ON DELETE CASCADE,
    user_id    bigint      NOT NULL,
    banned_by  bigint      NOT NULL,
    reason     text        NULL CHECK (char_length(reason) <= 2048),  -- 512 perceived characters, checked in core
    banned_at  timestamptz NOT NULL,
    PRIMARY KEY (guild_id, user_id)
);
```

The outbox comes first because step (a) needs it and Flyway refuses a lower version added after a higher one ran.

- **Events** (R16) are written to `outbox` and deleted again in the same transaction as the change, as
  `JdbcUserAccountEventPublisher` in identity-access does; Debezium relays them from the change log. `aggregate_type`
  = `guild`, `aggregate_id` = guild id, so the topic is `message.guild.v1` and one guild's events keep their order.
  Event types: `GuildCreated`, `GuildUpdated`, `GuildDeleted`, `ChannelCreated`, `ChannelUpdated`, `ChannelDeleted`,
  `MemberAdded`, `MemberRemoved` (`reason` = `LEFT`, `KICKED` or `BANNED`), `OwnershipTransferred`. Banning a user
  who is not a member writes no event. Every payload holds `eventId`, `guildId` and `occurredAt`, then: `guild` (and
  `channels` for `GuildCreated`), `channel`, `channelId`, `userId` (+ `joinedAt` or `reason`), or `previousOwnerId` and
  `newOwnerId`. Ids are strings. Nothing is written or announced when an update changes nothing.
- **Infrastructure** (edit the files in the worktree, run them from the main checkout):
  `infrastructure/components/kafka/connectors/message-outbox.json` (copy of `identity-access-outbox.json` with
  `topic.prefix` `message`, slot and publication `message_outbox`, `table.include.list` `message.outbox`, heartbeat on
  `message.relay_heartbeat`, topic replacement `message.${routedByValue}.v1`, credentials `MESSAGE_DEBEZIUM_*`), and
  `infrastructure/components/postgresql/scripts/create-relay-role.sh message` creates the role and the publication for
  the `message` schema (`identity-access` stays the default). `MESSAGE_DEBEZIUM_*` live in
  `infrastructure/components/postgresql/.env` next to the identity-access pair.
- **Ids**: guild and channel ids come from the Snowflake generator used for messages (the same instance, port
  `shared.port.LongIdGenerator`), so no two ids of one worker collide. Invite codes are 8 random characters of
  `InviteCode.ALPHABET`; a primary-key clash draws again.
- **Creating a guild** creates the owner's `member` row and a first channel named `general`, in one transaction.
- **Invite limits**: `maxUses` 1–1000 or null (no limit); `expiresInSeconds` 60 s – 30 days or null (never expires).
  No public preview endpoint: the client learns the guild from the join response.

**Concurrency**:

- Every write that changes membership or ownership (join, leave, kick, ban, transfer, delete guild) first locks the
  guild row with `SELECT ... FOR UPDATE`, so these run one at a time per guild. Without it a join and a ban of the
  same user can interleave and leave a banned user as a member.
- An invite use is one statement: `UPDATE invite SET uses = uses + 1 WHERE code = ? AND (max_uses IS NULL OR uses <
  max_uses) AND (expires_at IS NULL OR expires_at > now)`; no row updated means used up or expired (410). Joining
  while already a member returns 200 and does not count a use; a banned user gets 403.
- Ownership goes only to a current member, checked under the guild lock.
- Deleting a channel calls the message context's `RequestChannelPurgeUseCase` (through its api, R1) in the same
  transaction (R11); deleting a guild does that for every channel, then deletes the guild (cascades) and writes
  `GuildDeleted`.

**Change in the message context**: `ChannelMembership.accessOf(UserId, ChannelId)` returns a `ChannelAccess`: the
channel's `GuildId` and the caller's role (`NONE`, `MEMBER`, `OWNER`) in one query (join `guild.owner_id`); `canPost`
stays as a shortcut on it.
`DeleteMessageService` then lets the author or the owner delete; editing stays the author's. The `guildId` it returns
is what realtime needs on message events (R16).

**Core layout**:

```
guild/api/command/   CreateGuild, UpdateGuild, DeleteGuild, TransferOwnership, CreateChannel, UpdateChannel,
                     DeleteChannel, CreateInvite, RevokeInvite, JoinByInvite, LeaveGuild, KickMember, BanMember,
                     UnbanMember (each *UseCase)
guild/api/query/     ListMyGuilds, GetGuild, ListMembers, ListBans, ListInvites
guild/api/exception/ GuildNotFound, GuildAccessDenied(reason), InviteUnusable(reason), OwnerCannotLeave, ...
guild/internal/application/  services and one GuildPermissions policy (R14)
guild/internal/port/         GuildRepository, ChannelRepository, MemberRepository, BanRepository,
                             InviteRepository, InviteCodeGenerator, GuildEventPublisher (outbox)
```

As built: the exceptions are `GuildAccessDeniedException` (`NOT_A_MEMBER`, `NOT_THE_OWNER`, `BANNED`; 403),
`InviteNotFoundException` (404), `InviteUnusableException` (`EXPIRED`, `USED_UP`; 410 `invite_unusable`),
`OwnerCannotLeaveException` (409 `owner_cannot_leave`), `OwnerProtectedException` (409 `owner_protected`) and
`NotAMemberException` (422 `not_a_member`, transfer only). `GuildAccess` loads the guild, locked or not, and applies
`GuildPermissions`. Kicking a non-member and unbanning a user who is not banned succeed and announce nothing; leaving
is refused (403) for a non-member. Members are listed by user id, `limit` 1–1000, default 100.

**Build order**, each step built and tested before the next: (a) guilds and channels with the outbox; (b) invites,
join and members; (c) leave, kick, ban and unban, ownership transfer, and `accessOf` in the message context. Then
realtime (R16).

## R18. Guild icon: presigned PUT and a ledger, as attachments

Built 2026-12-06. The flow is profile's avatar flow (spec 014: ask, upload straight to storage, confirm, a ledger and a
sweeper), on the R2 bucket and with the ticket rule of attachments (R4, R5) instead of Cloudinary. Owner only (R14).

**Flow**:

1. `POST /guilds/{id}/icon/upload {contentType, size}`: the type and size the client declares are checked, then a
   ledger row is written and a presigned PUT signed for `guilds/{guildId}/icon/{imageId}` (`imageId` a UUIDv7). The PUT
   fixes type and length and can only create the object (`If-None-Match: *`), so a file never changes once there.
2. The client PUTs the file.
3. `POST /guilds/{id}/icon/commit {imageId}`: the first 512 KiB of the stored file are read **before** the transaction
   and sniffed (`shared.image.ImageSniffer`, shared with attachments); a refused file has its row discarded (no longer
   pending) and is left to the sweeper. Then, under the guild lock: the row stops being pending, every other pending
   ticket of the guild is discarded, the former icon is retired, `guild.icon_id` is set and `GuildUpdated` is written to
   the outbox. Committing the current icon again answers 200 and announces nothing.
4. `DELETE /guilds/{id}/icon` retires the icon and announces `GuildUpdated`; with no icon it does nothing.
5. Deleting the guild discards its pending tickets and retires its icon in the same transaction as the delete.

**Ledger** `guild_icon_upload` (`V5`), one row per key that was authorized or retired, no foreign key to `guild` so a
deleted guild's files are still swept:

| Row | `expires_at` | `delete_after` |
|---|---|---|
| ticket issued | `now + ticket lifetime` | `ticket_closed_at` = `expires_at + grace` |
| committed (current icon) | null | unchanged (`ticket_closed_at`) |
| refused file, or another ticket of the guild ended by a commit or a guild delete | null | unchanged |
| former icon retired (replaced, removed, guild deleted) | null | `max(now, ticket_closed_at)`; a row is written if none is left |
| failed sweep | unchanged | `max(now + retry delay, ticket_closed_at)` |

No statement makes a row due before `ticket_closed_at` (a `CHECK` holds it), because a signed upload cannot be revoked
(R5). The **sweeper** (every minute, 100 rows, `FOR UPDATE SKIP LOCKED`, one transaction per row) asks the guild: when
it exists and its icon is this image, only the row goes (the current icon whose ticket has closed); otherwise the file
is deleted, then the row. A failed delete postpones the row.

**Races**: commit, remove and delete all take the guild lock. The sweeper locks the row; a concurrent retire of the
same image waits on that row, and if the sweeper removed it the retire writes a new row (`INSERT ... ON CONFLICT`), so
the file of a removed icon is never forgotten.

**Limits** (`message.guild-icons.*`, profile's avatar values): JPEG, PNG or WebP; at most 5 MB and 1024 px a side (no
minimum); ticket 5 minutes, grace 10 minutes. The declared type and size are checked at the ticket, the sniffed format
and dimensions at commit; R2 enforces the declared length.

**Serving**: the client builds `{R2 public URL}/guilds/{guildId}/icon/{iconId}` from the guild's `iconId`, as for
attachments. Keys never repeat, so the URL can be cached forever.

**Errors**: `GuildIconRejectedException` with `UPLOAD_NOT_FOUND` (404), `UPLOAD_EXPIRED` (410 `upload_expired`),
`UPLOAD_INCOMPLETE` (409 `upload_incomplete`), and `FORMAT_NOT_ALLOWED`, `FILE_TOO_LARGE`, `DIMENSIONS_NOT_ALLOWED`,
`UNREADABLE_IMAGE` (422 `image_rejected`, field `icon`). Storage failures are `StorageUnavailableException` (503),
moved to `shared.exception` from the message context since both contexts use it.

## R19. Membership cache

Built 2026-12-07. `JdbcChannelMembership` remembers, per instance, the access that lets a user into a channel, keyed by
`(userId, channelId)`, for at most `message.membership-cache.ttl` (5 minutes) and up to `max-entries` (100,000; a full
cache is cleared and refilled). "No access" is never remembered, so joining needs no announcement.

**Forgetting**: the realtime feed (R16) passes every event of `message.guild.v1` to `AccessChanges` before dispatching
it, which calls the message context's `ApplyMembershipChangeUseCase`; the port `ChannelAccessCache` is implemented by
the same adapter.

| Event | Forgets |
|---|---|
| `MemberRemoved` | the user's entries for that guild |
| `OwnershipTransferred` | the entries of the previous and the new owner for that guild |
| `ChannelDeleted` | every entry of the channel |
| `GuildDeleted` | every entry of the guild |
| an event that cannot be read, or lacks its ids | everything |

**When the cache may be trusted**: it starts suspended and remembers nothing until the feed holds the guild topic with
its positions fixed (`Consumer.position` after the seek, since a seek is lazy). Whenever the feed's consumer goes away
(failure or shutdown) the cache is cleared and suspended again. A lookup stores its answer only if no forget, suspend
or resume ran while it read the database (an epoch counter, checked before and after storing), so a read of the state
from before a kick is never stored after the kick was announced.

**Accepted staleness**: a change reaches the cache after the outbox relay and Kafka, usually well under a second, on
every instance alike, the one that made the change included. If the relay stops, the TTL bounds how long a removed user
can still read or post. Partitions added to the guild topic later are found within `topic-check-interval` (1 minute)
and read from their beginning.

## R10. Defaults (confirmed 2026-12-07)

| Item | Default |
|---|---|
| `PENDING` ticket lifetime | 15 minutes |
| `UPLOADED` lifetime (time to send after completing) | 6 hours |
| Grace for slow uploads and for `CLAIMED`/`RELEASING` | 10 minutes |
| Largest file | 25 MB |
| Files per message | 10 |
| Who deletes a message | the author or the guild owner (R14) |
| Member fields | `joinedAt` only |
| Invite without expiry | allowed (`expiresAt` null) |
