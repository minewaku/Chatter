---

description: "Task list for the message service rebuild"
---

# Tasks: Message Service Rebuild (message-next)

**Input**: [spec.md](spec.md), [plan.md](plan.md), [research.md](research.md), [data-model.md](data-model.md),
[contracts-http.md](contracts-http.md)

Written after the fact: done work is ticked, with the research entry it follows. Build and test from
`services/message-next` with `./mvnw test` (never bare `mvn`). Infrastructure runs from the main checkout.

## Phase 1: Setup

- [X] T001 Four modules, final artifact names and root package `com.minewaku.chatter.message` (R1)
- [X] T002 Postgres schema `message` with Flyway; Scylla tables created at start-up; Vault for the JWT key, Redis and
  R2 credentials (R13)

## Phase 2: Message write path (US2)

- [X] T003 Models `Message`, `Attachment`, `AttachmentUpload`, ids (R2, R6, R8)
- [X] T004 Upload tickets, completion with image sniffing, send with claim, edit, delete (R3, R4, R7, R12)
- [X] T005 Ledger `attachment_upload` and its sweeper (R5)
- [X] T006 Channel purge queue and job (R11)
- [X] T007 Message events on `message.message.v1` (R13, R16)

## Phase 3: History (US2)

- [X] T008 `channel_bucket` index and paging before, after, around (R15)

## Phase 4: Guild context (US1)

- [X] T009 Guilds and channels with the outbox and the Debezium connector (R17 step a)
- [X] T010 Invites, join and members (R17 step b)
- [X] T011 Leave, kick, ban, unban, ownership transfer, `ChannelMembership.accessOf` (R14, R17 step c)

## Phase 5: Guild icon (US4)

- [X] T012 Presigned upload, commit, removal, ledger `guild_icon_upload`, sweeper (R18)

## Phase 6: Realtime (US3)

- [X] T013 Events carry `guildId`, `createdAt` and the sender's nonce (R16 step 1a)
- [X] T014 Socket `/api/v1/ws`, session registry, reaper (1b)
- [X] T015 Event feed without a consumer group and the dispatcher (1c)
- [X] T016 One gateway route `/api/v*/ws` (1d)

## Phase 7: Membership cache (US5)

- [X] T017 `ApplyMembershipChangeUseCase`, port `ChannelAccessCache`, cache in `JdbcChannelMembership` (R19)
- [X] T018 `AccessChanges` on the event feed; cache trusted only while the feed holds the guild topic (R19)

## Phase 8: Quality

- [X] T019 Tests: `SendMessageService`, `EditMessageService`, `CompleteAttachmentUploadService`,
  `RequestAttachmentUploadsService`, `SweepAttachmentUploadsService`, `ImageSniffer`
- [X] T020 Web slice for the message and attachment controllers (`MessageWebTest`)
- [X] T021 Adapter tests: R2 (emulator contract and key layout), Redis nonce, Kafka publisher
- [X] T022 ArchUnit: core free of frameworks, port to adapter map, the two contexts only through `api`, presentation
  free of infrastructure and internals
- [X] T023 Gateway: drop the legacy Cloudinary webhook routes
- [X] T024 R10 defaults confirmed (2026-12-07)

## Phase 9: Open

- [X] T025 End-to-end run with Postgres, Kafka, Debezium, Scylla, Redis and Vault started from the main checkout:
  create a guild, join from a second user, send with an attachment through the gateway, see `MESSAGE_CREATE` on the
  second socket, kick and see `GUILD_DELETE` and a 403 on the next send (spec SC-003, SC-004). Passed 2026-12-07
  (36 checks): accounts from identity-access, file to the real R2 bucket, all calls and both sockets through the
  gateway; the kicked socket received nothing more and the guild delete reached the owner as `GUILD_DELETE DELETED`
- [ ] T026 Presence and typing on Redis (R16, later)
- [ ] T027 Swap: rename `services/message-next` to `services/message` and retire the legacy service
