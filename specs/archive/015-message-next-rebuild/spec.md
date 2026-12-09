# Feature Specification: Message Service Rebuild (message-next)

**Feature Branch**: `worktree-message-next`

**Created**: 2026-12-07 (written after the fact; the design was settled in [research.md](research.md) R1–R19)

**Status**: Built, end-to-end run against the real infrastructure pending

**Input**: Rebuild `services/message` as `services/message-next`, with the layering of profile, so the swap is a
directory rename. The legacy service is read-only reference material.

## Scope

**In scope**: guilds, channels, invites, members, bans and ownership (the guild context); sending, editing, deleting
and reading messages with attachments (the message context); guild icons; realtime delivery over one WebSocket per
client; the purge of deleted channels; the membership cache; the gateway routes for all of it.

**Out of scope**: presence and typing indicators (R16, later, on Redis); custom roles and per-channel permissions
(R14: two roles only); a public invite preview; search; reactions, threads and pins; author names and avatars (the
profile service owns them); retiring `services/message` (a later rename).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Guilds, channels and membership (Priority: P1)

A user creates a guild, gets a first channel `general`, invites others with a code, and as the owner renames, deletes,
kicks, bans, unbans and hands over ownership. A member reads and posts in every channel and may leave.

**Independent Test**: the guild endpoints alone, with no message ever sent (`GuildWebTest`, guild service tests,
guild JDBC tests).

**Acceptance Scenarios**:

1. **Given** a signed-in user, **When** they create a guild, **Then** they are its owner and a member, and it has one
   channel `general`.
2. **Given** a valid invite, **When** a user joins, **Then** they become a member and the use is counted once; joining
   again counts nothing; a banned user gets 403; an expired or used-up invite gets 410.
3. **Given** the owner, **When** they try to leave, **Then** they get 409 `owner_cannot_leave` until they transfer
   ownership to a current member or delete the guild.
4. **Given** a join and a ban of the same user at the same moment, **When** both run, **Then** the user is never left
   both banned and a member (guild row lock, R17).
5. **Given** a deleted channel or guild, **When** the deletion commits, **Then** a purge of its files and messages is
   queued in the same transaction (R11).

---

### User Story 2 - Sending and reading messages with attachments (Priority: P1)

A member uploads files straight to storage, completes each, then sends one message naming them. The message is
written once, already holding its files. History is read newest first, by page, before, after or around a message.

**Independent Test**: the message and attachment endpoints and services with fakes (`MessageWebTest`,
`SendMessageServiceTest`, `CompleteAttachmentUploadServiceTest`, `ReadHistoryServiceTest`, the ledger and Scylla tests).

**Acceptance Scenarios**:

1. **Given** completed uploads and a nonce, **When** the message is sent, **Then** every upload is claimed or none is
   (409 `attachment_not_usable`), and the message is written once holding them in the order the client named them.
2. **Given** the same nonce sent twice, **When** the second request arrives, **Then** it returns the first message id
   (200 `repeated:true`) and writes nothing new.
3. **Given** a file declared as an image, **When** it is completed, **Then** its type and dimensions are read from its
   bytes; a file that is not the image it claims is refused and later deleted.
4. **Given** an edit that drops an attachment, **When** it runs, **Then** the file is marked releasing before the
   message is rewritten, and deleted only after the sweeper confirms the message no longer holds it (R5, R12).
5. **Given** the author or the guild owner, **When** they delete a message, **Then** it is deleted; another member
   gets 403; only the author edits.
6. **Given** a reconnecting client, **When** it reads `after` the newest id it saw until a short page, **Then** it has
   every message it missed.

---

### User Story 3 - Realtime delivery (Priority: P1)

A client opens one socket, identifies with its access token and receives every message and membership event of every
guild it belongs to. A kicked, banned or leaving user stops receiving the guild at once.

**Independent Test**: `RealtimeSocketTest`, `RealtimeDispatcherTest`, `EventFeedTest`, `SessionRegistryTest`.

**Acceptance Scenarios**:

1. **Given** a connected client, **When** it does not identify within 10 s, sends no heartbeat for 60 s, sends a
   malformed frame or reads too slowly, **Then** it is closed with 4001, 4003, 4004 or 4005.
2. **Given** a message sent in a guild, **When** it is written, **Then** every identified session of every member gets
   `MESSAGE_CREATE` with the sender's nonce.
3. **Given** a member who is kicked, **When** the change commits, **Then** their sessions get `GUILD_DELETE` and no
   further event of that guild; the other members get `GUILD_MEMBER_REMOVE`.

---

### User Story 4 - Guild icon (Priority: P2)

The owner uploads an icon straight to storage and commits it; the former icon is deleted once no ticket can still
deliver a file to its key (R18).

**Independent Test**: `GuildIconWebTest`, `GuildIconServicesTest`, `JdbcGuildIconUploadRepositoryTest`.

---

### User Story 5 - Access checks stay cheap (Priority: P2)

Every send, read, edit and upload checks membership. Repeated checks for the same user and channel are answered from
memory, and a removal takes effect as soon as its announcement arrives (R19).

**Independent Test**: `AccessMemoryTest`, `MembershipJdbcTest`, `AccessChangesTest`.

**Acceptance Scenarios**:

1. **Given** a member checked once, **When** they post again, **Then** the database is not asked again.
2. **Given** a member who was kicked, **When** `MemberRemoved` reaches the instance, **Then** their next request is
   refused.
3. **Given** the event feed is down, **When** requests arrive, **Then** every check reads the database.

### Edge Cases

- A channel that does not exist answers 403 like one the caller may not see.
- A crash at any step leaves at worst a file kept until its ticket closes; never a message pointing at a deleted file
  (R5).
- An upload ticket cannot be revoked, so no file or ledger row is removed before the ticket's close plus grace.
- Message events are best effort (recovered with `after`); guild events go through the outbox and are not lost (R16).

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Two roles only, owner and member, with the permissions of research R14, checked by one policy.
- **FR-002**: Guild changes and their events are written in one transaction (outbox, relayed to `message.guild.v1`).
- **FR-003**: A message is written once, with its attachments; attachments are uploaded first (R3, R4).
- **FR-004**: Sends with a nonce are idempotent for at least 10 minutes (R7).
- **FR-005**: Files are deleted only by the sweepers and the purge, after the checks of R5, R11 and R18.
- **FR-006**: History pages are 1–100 messages, newest first, anchored on at most one of before, after, around (R15).
- **FR-007**: One WebSocket per client at `/api/v1/ws`; the server decides what a session receives (R16).
- **FR-008**: Membership answers that grant access may be cached for at most 5 minutes and are forgotten on the
  guild events that take access away (R19).
- **FR-009**: Ids travel as strings; message ids are Snowflakes carrying their creation time (R8).
- **FR-010**: Core depends on no framework but `spring-tx` and `spring-context`; each port has one adapter at a fixed
  package; the two contexts talk only through their `api` packages (enforced by ArchUnit).

### Key Entities

Guild, Channel, Member, Invite, Ban, GuildIconUpload (Postgres); Message with its Attachments (ScyllaDB);
AttachmentUpload ledger row and ChannelPurge (Postgres). Shapes in [data-model.md](data-model.md).

## Success Criteria *(mandatory)*

- **SC-001**: Every route of [contracts-http.md](contracts-http.md) answers as specified (web slice tests).
- **SC-002**: `./mvnw test` in `services/message-next` passes, the ArchUnit rules included.
- **SC-003**: A kicked user's open socket stops receiving the guild, and their next request is refused, within a
  second of the change in normal operation.
- **SC-004**: With Postgres, Kafka, Debezium, Scylla, Redis and Vault from the main checkout, a message sent through
  the gateway reaches a second client's socket. (Pending.)

## Defaults

Confirmed 2026-12-07 (research R10): ticket 15 minutes, uploaded file kept 6 hours, grace 10 minutes, files up to
25 MB, 10 files per message, author or owner deletes, members carry only `joinedAt`, invites may never expire.
