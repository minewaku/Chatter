# Implementation Plan: Message Service Rebuild (message-next)

**Branch**: `worktree-message-next` (spec directory `015-message-next-rebuild`) | **Date**: 2026-12-07 |
**Spec**: [spec.md](spec.md)

Written after the fact, to record how the service was built. Decisions: [research.md](research.md). Shapes:
[data-model.md](data-model.md). Routes: [contracts-http.md](contracts-http.md). Work items: [tasks.md](tasks.md).

## Summary

A four-module Spring Boot service with the layering of profile. Core holds two contexts, `guild` (Postgres, JDBC,
transactional, outbox) and `message` (ScyllaDB for messages, a Postgres ledger for uploads), each with `api` and
`internal`. Files go straight from the client to Cloudflare R2 with presigned PUTs; ledgers and sweepers make sure no
file is lost or orphaned. Realtime runs inside the service: every instance reads both Kafka topics without a consumer
group and fans events out to its own sockets. A per-instance cache answers membership checks and is kept in step by
the same feed.

## Technical Context

**Language/Version**: Java 21, Spring Boot 4 parent

**Primary Dependencies**: core: `spring-tx`, `spring-context`. Infrastructure: `JdbcClient`, Flyway, the DataStax
driver (Spring Cassandra), Spring Data Redis, Spring Kafka, AWS SDK v2 S3 (for R2), `java-uuid-generator`.
Presentation: Spring MVC, Spring WebSocket, Spring Security resource server. Start: Spring Cloud Vault, Eureka client.

**Storage**: Postgres schema `message` (guild context, upload ledgers, purge queue, outbox); ScyllaDB keyspace
`message` (tables `message`, `channel_bucket`); Redis keys `message:nonce:*`; R2 keys `messages/…` and `guilds/…`.

**Testing**: JUnit 5, AssertJ, Mockito; Testcontainers for Postgres 17, Kafka, Redis 7, ScyllaDB and an S3 emulator
(RustFS); `@WebMvcTest` slices; ArchUnit. Run with `./mvnw test` in `services/message-next` (never bare `mvn`).

**Constraints**: infrastructure runs from the main checkout, never composed up from the worktree; `services/message`
is not modified; outside traffic goes through the gateway (port 5004 behind `lb://MESSAGE`).

## Structure

```text
services/message-next/
├── message-core/            guild/{api,internal}, message/{api,internal}, shared/{model,port,image,text,exception}
├── message-infrastructure/  adapter/outbound/<capability>/<role>/<technology>, integration/*, security
│   └── resources/db/migration   V1 guild … V5 guild_icon_upload
├── message-presentation/    attachment, guild, message (web, dto, scheduling); realtime/{socket,session,fanout}
└── message-start/           application, Vault key loading, application.yml
services/api-gateway/        MESSAGE routes: guilds, invites, channels, attachments, ws
infrastructure/components/   kafka/connectors/message-outbox.json, postgresql relay role, scylladb
```

## Build order (as it happened)

1. Message write path: attachments first, ledger, send, edit, delete, sweeper, channel purge (R3–R7, R11, R12).
2. History with the bucket index (R15).
3. Guild context in three steps: guilds and channels with the outbox; invites and members; leave, kick, ban,
   ownership and `accessOf` (R14, R17).
4. Guild icon (R18).
5. Realtime: event payloads, socket and registry, Kafka fan-out, one gateway route (R16).
6. Membership cache (R19), tests for the remaining services and adapters, ArchUnit rules.
7. End-to-end run with the real infrastructure (pending, see tasks.md).

## Risks kept in view

| Risk | Mitigation |
|---|---|
| A file deleted while a message still points at it | Ledger first, message decides, tickets cannot be revoked (R5) |
| A kicked user keeps receiving or posting | Outbox for guild events; session registry and cache forget on `MemberRemoved`; cache TTL 5 min (R16, R19) |
| A realtime feed that silently stops | Cache suspended while the feed is down; clients recover messages with `after` |
| Two instances with the same worker id | `message.ids.worker-id` must differ per instance (R8) |
