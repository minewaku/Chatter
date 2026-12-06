# Data Model: Message Service Rebuild (message-next)

Decisions are in [research.md](research.md). Postgres holds the guild context and the upload ledger; ScyllaDB holds
messages. Schemas are sketches: names and limits follow the core model, migrations are written with the adapters.

## Postgres

### `attachment_upload` (the upload ledger, R4/R5)

One row per storage key that is **not** referenced by a message, and per upload ticket that can still deliver a file.
A key referenced by a message has no row once its ticket is closed (R5, "Tickets cannot be revoked").

| Column | Type | Rules |
|---|---|---|
| `attachment_id` | `uuid` PK | UUIDv7. The key is `messages/{channel_id}/{attachment_id}`. |
| `channel_id` | `bigint NOT NULL` | The channel the upload was asked for. A claim must name the same channel. |
| `owner_id` | `bigint NOT NULL` | The uploader. Only the owner may complete or send it. |
| `state` | `text NOT NULL` | `PENDING`, `UPLOADED`, `CLAIMED`, `RELEASING`, `DISCARDED`. |
| `file_name` | `text NOT NULL` | Declared at the ticket, 1–255 characters, no slash. |
| `content_type` | `text NOT NULL` | Declared at the ticket; replaced by the sniffed type for images at `complete`. |
| `size` | `bigint NOT NULL` | Declared at the ticket; the real size after `complete`. |
| `width`, `height` | `integer NULL` | Set together at `complete` for images. |
| `message_id` | `bigint NULL` | Set in `CLAIMED` and `RELEASING`. |
| `expires_at` | `timestamptz NULL` | `PENDING`: last moment of the ticket. `UPLOADED`: last moment it can be sent. Null otherwise. |
| `delete_after` | `timestamptz NOT NULL` | When the sweeper looks at the row. Never before `ticket_closed_at`. |
| `ticket_closed_at` | `timestamptz NULL` | The ticket's `expires_at + grace`, set at the ticket request and never changed. No row is due or removed before it. Null only for a `RELEASING` row inserted when no row was left, which means the ticket is closed. |
| `created_at` | `timestamptz NOT NULL` | |

Indexes: `(delete_after)` for the sweeper; `(channel_id)` for channel deletion.

Transitions (every one is a single conditional statement):

| From | To | By | `delete_after` |
|---|---|---|---|
| — | `PENDING` | ticket request | `expires_at + grace` |
| `PENDING` | `UPLOADED` | `complete` | new `expires_at + grace` |
| `PENDING` | `DISCARDED` | `complete` refused the file | unchanged (`ticket_closed_at`) |
| `UPLOADED` | `CLAIMED` | send, step a (all ids or none) | `max(now + grace, ticket_closed_at)` |
| `CLAIMED` | `CLAIMED` | retry of the same send (same message id) | `max(now + grace, ticket_closed_at)` |
| `CLAIMED` | — (row deleted) | send, step c, once `ticket_closed_at` has passed; otherwise the sweeper finding the message | — |
| any or — | `RELEASING` | message delete or edit, before the Scylla write | `max(now + grace, ticket_closed_at)`; an existing row keeps its `ticket_closed_at` |
| any | any | postpone after a failed sweep | `max(now + retry delay, ticket_closed_at)` |
| any | — (row deleted) | sweeper, after deleting the object or confirming the reference | — |

### `channel_purge` (R11)

| Column | Type | Rules |
|---|---|---|
| `channel_id` | `bigint` PK | A second request for the same channel keeps the first row. |
| `channel_created_at` | `timestamptz NOT NULL` | The first message bucket to delete. |
| `delete_after` | `timestamptz NOT NULL` | Due time; moved forward after a failure. |
| `created_at` | `timestamptz NOT NULL` | |

### Guild context tables

`guild`, `channel`, `member` and `invite` as in the core model (`V1__create_guild.sql`). `member (guild_id, user_id)` is
the primary key and `channel (guild_id)` is indexed, so the membership check is one indexed join. `outbox` and
`relay_heartbeat` (`V3__create_outbox.sql`) carry guild events to `message.guild.v1`; `ban (guild_id, user_id)`
(`V4__create_ban.sql`) keeps banned users out. All of them go when their guild is deleted (`ON DELETE CASCADE`), the
outbox excepted, which is empty at rest. See research R17.

### `guild_icon_upload` (the guild icon ledger, R18)

| Column | Type | Rules |
|---|---|---|
| `image_id` | `uuid` PK | The key is `guilds/{guild_id}/icon/{image_id}`. |
| `guild_id` | `bigint NOT NULL` | No foreign key: the rows of a deleted guild stay until their files are swept. |
| `expires_at` | `timestamptz NULL` | Set while the ticket can be committed; null once the row only waits for the sweeper. |
| `ticket_closed_at` | `timestamptz NULL` | `expires_at + grace`, never changed; null only for a row written by a retire when none was left. |
| `delete_after` | `timestamptz NOT NULL` | Due time; `CHECK (delete_after >= ticket_closed_at)`. |
| `created_at` | `timestamptz NOT NULL` | |

Indexes: pending tickets by guild (`WHERE expires_at IS NOT NULL`), and `delete_after` for the sweeper. The transitions
are in research R18.

## ScyllaDB

```sql
CREATE TYPE attachment (
    id uuid,
    file_name text,
    content_type text,
    size bigint,
    width int,
    height int
);

CREATE TABLE message (
    channel_id bigint,
    bucket int,                -- from the time in id, UTC (R9)
    id bigint,                 -- MessageId, time-ordered (R8)
    author_id bigint,
    content text,
    reply_to bigint,
    attachments list<frozen<attachment>>,
    edited_at timestamp,
    PRIMARY KEY ((channel_id, bucket), id)
) WITH CLUSTERING ORDER BY (id DESC);
```

The send time is not stored: it is in `id`.

## Core model (`message-core`)

| Type | Package | Kind | Notes |
|---|---|---|---|
| `UserId`, `GuildId`, `ChannelId` | `shared.model` | value objects | Positive `long`. |
| `ImageId` | `shared.model` | value object | UUID (guild icon). |
| `Guild`, `Channel`, `Member`, `Invite`, `Ban` | `guild.internal.model` | records | See R2. |
| `GuildRole`, `GuildEvent` | `guild.internal.model` | enum, sealed interface | R14, R17. |
| `GuildName`, `GuildDescription`, `ChannelName`, `ChannelTopic`, `InviteCode`, `BanReason` | `guild.internal.model` | value objects | |
| `MessageId` | `message.internal.model` | value object | Positive `long`, comparable. |
| `MessageContent` | `message.internal.model` | value object | ≤ 4000 perceived characters, line breaks and tabs allowed. |
| `Message` | `message.internal.model` | record | Text or at least one attachment; ≤ 10 attachments, no duplicates. |
| `AttachmentId` | `message.internal.model` | value object | UUIDv7. |
| `Attachment` | `message.internal.model` | record | Metadata held inside a message. |
| `StoredAttachment` | `message.internal.model` | record | `(channelId, attachmentId)`: where a file lives, as core names it. |
| `AttachmentUpload`, `UploadState` | `message.internal.model` | record, enum | One ledger row. |
| `GuildIconUpload` | `guild.internal.model` | record | One row of the guild icon ledger (R18). |
| `SendNonce` | `message.internal.model` | value object | Client nonce, 1–64 characters. |
| `ChannelPurge` | `message.internal.model` | record | One deleted channel waiting to be purged. |

## Ports of the message context

| Port | Purpose |
|---|---|
| `AttachmentStorage` | Sign an upload, read a file's first bytes and size, delete a file. |
| `AttachmentUploadRepository` | The ledger: insert, mark uploaded, claim, release, lock the next due row, postpone, delete. |
| `MessageLog` | Append, find and delete messages (Scylla). |
| `ChannelMembership` | `accessOf`: the channel's guild and the caller's role in it (`NONE`, `MEMBER`, `OWNER`); resolves the guild from the channel itself. |
| `SendDeduplication` | Reserve `(channel, author, nonce)` for a message id (R7). |
| `MessageIdGenerator` | Next `MessageId`. |
| `MessageEventPublisher` | Publish created, edited and deleted messages for fan-out. |
| `ChannelPurgeRepository` | The queue of deleted channels to purge. |
| `shared.port.UniqueStringIdGenerator` | UUIDv7 text, for attachment ids. |
