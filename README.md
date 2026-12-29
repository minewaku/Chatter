# Chatter

A real-time chat platform in the spirit of Discord: guilds, channels, messages with attachments, typing indicators and
presence. The backend is a set of Spring Boot microservices behind one API gateway, with Kafka and change data capture
between them and a single WebSocket per client for live events. The web client is a React single-page app.

![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0-brightgreen)
![Kafka](https://img.shields.io/badge/Apache%20Kafka-Debezium%20CDC-black)
![ScyllaDB](https://img.shields.io/badge/ScyllaDB-6.2-blue)
![React](https://img.shields.io/badge/React-19-61dafb)

![Chatter: one user watches #general while two others type and send; typing indicators and messages arrive live](docs/screenshots/realtime.gif)

## Contents

- [Features](#features)
- [Screenshots](#screenshots)
- [Architecture](#architecture)
- [Services](#services)
- [Design highlights](#design-highlights)
- [Technology](#technology)
- [Repository layout](#repository-layout)
- [Getting started](#getting-started)
- [Testing](#testing)
- [Documentation](#documentation)

## Features

- **Accounts and sessions:** registration with email verification, sign-in, short-lived RS256 access tokens, refresh
  tokens in an HTTP-only cookie with rotation and reuse detection, session listing and revocation, email, username and
  password changes, account closure.
- **Profiles:** display data plus avatar and banner images uploaded straight to object storage.
- **Guilds:** guilds with channels, invites (use limits and expiry), members, kick, ban, ownership transfer, guild icons.
- **Messages:** send, edit, delete and page through history; up to 10 attachments per message; replies; idempotent
  sends through a client nonce.
- **Realtime:** one WebSocket per client delivers message, guild, channel and member events, typing indicators and
  online/offline presence.

## Screenshots

| | |
|:-:|:-:|
| ![A guild channel with replies and members online](docs/screenshots/chat.png) | ![An image attachment and a reply in #design](docs/screenshots/design.png) |
| **Guild channel:** messages, replies, roles and presence | **Attachments:** images upload straight to object storage |
| ![Home with the user's guilds](docs/screenshots/home.png) | ![Profile settings with avatar and banner](docs/screenshots/profile.png) |
| **Home:** create a guild, join with an invite, jump back in | **Profile:** display name, bio, cropped avatar and banner |
| ![Guild settings](docs/screenshots/guild-settings.png) | ![Invite dialog](docs/screenshots/invite.png) |
| **Guild settings:** icon, name, bans, ownership | **Invites:** links with expiry and use limits |
| ![Account settings with active sessions](docs/screenshots/account.png) | ![Sign-in page](docs/screenshots/login.png) |
| **Account:** email, username, password, sessions, closure | **Sign in** |

The pictures are taken from the running app by a Playwright script that seeds its own demo users and guilds:
`npm run screenshots` in `frontend/`, with the stack running.

## Architecture

```mermaid
flowchart LR
    client([Web / mobile client])

    subgraph edge[Edge]
        gw[API Gateway :5001<br/>routing · CORS · rate limits]
        reg[Service Registry :5000<br/>Eureka]
    end

    subgraph svc[Services]
        ia[identity-access :5002]
        pf[profile :5003]
        msg[message :5004<br/>REST + WebSocket]
    end

    subgraph data[Data and messaging]
        pg[(PostgreSQL)]
        redis[(Redis)]
        scylla[(ScyllaDB)]
        kafka{{Kafka}}
        dbz[Kafka Connect<br/>Debezium]
        vault[Vault]
        r2[(Cloudflare R2)]
    end

    client -- HTTPS / WSS --> gw
    gw -. lookup .-> reg
    gw --> ia & pf & msg
    gw -- rate-limit buckets --> redis
    ia & pf & msg -. register .-> reg

    ia --> pg & redis
    pf --> pg
    msg --> pg & redis & scylla
    pg -- outbox CDC --> dbz --> kafka
    kafka -- identityaccess.user.v1 --> pf
    kafka -- message.guild.v1 / message.message.v1 --> msg
    ia & pf & msg -. secrets, JWT keys .-> vault
    client -- presigned upload --> r2
```

- Every outside request enters through the **API gateway**, which finds services in the **Eureka** registry, applies CORS
  and per-user or per-address rate limits, and forwards the request. The gateway does not authenticate: each service
  validates the access token itself and denies by default.
- Services publish events through a **transactional outbox**. Debezium reads the outbox inserts from the PostgreSQL
  change log and publishes them to Kafka, so an event goes out if and only if its transaction commits.
- Files never pass through the services. The client gets a presigned URL, uploads to **Cloudflare R2**, then asks the
  service to complete the upload, which checks the file before using it.

## Services

| Service | Port | Responsibility | Stores |
|---|---|---|---|
| [`service-registry`](services/service-registry/README.md) | 5000 | Eureka server; every other service registers here | — |
| [`api-gateway`](services/api-gateway/README.MD) | 5001 | Single entry point: routing, CORS, rate limiting | Redis |
| [`identity-access`](services/identity-access/README.md) | 5002 | Accounts, email verification, authentication, sessions, account changes | PostgreSQL, Redis |
| [`profile`](services/profile/README.md) | 5003 | User profiles, avatars and banners; removes the profile of a closed account | PostgreSQL, R2 |
| [`message`](services/message/README.md) | 5004 | Guilds, channels, members, invites, messages, attachments, realtime socket, typing, presence | PostgreSQL, ScyllaDB, Redis, R2 |

Routes through the gateway:

| Path | Service |
|---|---|
| `/api/v1/auth/**`, `/api/v1/users/**`, `/api/v1/sessions/**` | identity-access |
| `/api/v1/profiles/**` | profile |
| `/api/v1/guilds/**`, `/api/v1/invites/**`, `/api/v1/channels/**`, `/api/v1/attachments/**` | message |
| `/api/v1/ws` (WebSocket) | message |

Kafka topics:

| Topic | Producer | Consumers |
|---|---|---|
| `identityaccess.user.v1` | identity-access (outbox, Debezium) | profile |
| `message.guild.v1` | message (outbox, Debezium) | message (every instance) |
| `message.message.v1` | message | message (every instance): messages, typing, presence |

## Design highlights

**Clean architecture per service.** Each Spring service is a multi-module Maven build: `*-core` (models, use cases,
ports, no framework), `*-infrastructure` (adapters), `*-presentation` (REST, error mapping, schedulers, sockets) and
`*-start` (wiring and configuration). ArchUnit tests enforce the boundaries.

**Message storage.** Messages live in ScyllaDB, partitioned by channel and time bucket, with Snowflake IDs that sort by
creation time. History pages with `before`, `after` or `around` an id, which lets a client catch up after a reconnect.

**Realtime delivery.** Clients open one socket, identify with their access token and heartbeat. Every message instance
reads the event topics in full and sends each event to the sockets it holds, so instances can be added without
coordination. Access is checked when an event is delivered: a kicked or banned member stops receiving that guild at
once.

**Presence and typing.** Live sessions are kept in Redis and renewed on every heartbeat. A Lua script decides atomically
whether a user came online or went offline, so each change is announced exactly once, and a periodic sweep handles
instances that crash. Typing is throttled to one announcement per user and channel every 5 seconds.

**Security.** Tokens are RS256 JWTs whose key pair is kept in Vault. Refresh tokens rotate on every use; presenting a
used one revokes the session. Sensitive configuration comes from Vault, and local secrets stay in gitignored `.env`
files.

**Resilience.** The gateway rate limits with Bucket4j on Redis and answers `429` with `Retry-After`. identity-access
wraps its Redis checks in Resilience4j circuit breakers. The profile service retries account events and sends what
still fails to a dead-letter topic.

## Technology

| Area | Tools |
|---|---|
| Language and frameworks | Java 21, Spring Boot 4.0 (services), Spring Boot 3.5 with Spring Cloud Gateway (gateway, registry) |
| Persistence | Spring Data JDBC, Flyway, PostgreSQL 17, ScyllaDB 6.2, Redis 7 |
| Messaging | Apache Kafka, Kafka Connect with the Debezium PostgreSQL connector |
| Realtime | Spring WebSocket |
| Security | Spring Security, RS256 JWT, HashiCorp Vault |
| Storage | Cloudflare R2 (S3 API, presigned uploads) |
| Resilience | Resilience4j, Bucket4j |
| Discovery | Spring Cloud Netflix Eureka |
| API documentation | springdoc-openapi (identity-access) |
| Logging | Log4j2 with daily file rotation (gateway), Logback (services) |
| Mail | Spring Mail with Thymeleaf templates |
| Testing | JUnit 5, Spring Boot Test, Testcontainers, ArchUnit, Playwright (web client) |
| Web client | React 19, Vite, TypeScript, TanStack Query, Zustand, Tailwind CSS, shadcn/ui |
| Operations | Docker Compose, Kafka UI, Cloudflare Tunnel |

## Repository layout

```text
Chatter/
├── infrastructure/
│   ├── components/          # one Docker Compose stack per component
│   │   ├── postgresql/      # shared PostgreSQL 17 (logical decoding on)
│   │   ├── redis/           # shared Redis 7
│   │   ├── scylladb/        # message store (owned by message)
│   │   ├── kafka/           # Kafka, ZooKeeper, Kafka Connect + Debezium, Kafka UI, topic and connector scripts
│   │   ├── vault/           # Vault with start, key and secret scripts
│   │   └── cloudflare/      # Cloudflare Tunnel for remote access
│   └── shared/scripts/      # helpers used across components
├── services/
│   ├── service-registry/
│   ├── api-gateway/
│   ├── identity-access/
│   ├── profile/
│   └── message/
├── frontend/                # React + Vite web client
├── docs/screenshots/        # README pictures, made by `npm run screenshots` in frontend/
└── specs/                   # briefs for work in progress; archive/ holds the frozen specs 001-015
```

## Getting started

### Prerequisites

- Java 21
- Docker with Docker Compose
- A Cloudflare R2 bucket (for attachments, avatars and guild icons)
- An SMTP account for verification mail (identity-access)

Each service builds with its own Maven wrapper (`./mvnw`); there is no root build.

### 1. Infrastructure

Every component has a `.env.example`; copy it to `.env` and fill in the values. Then start the components in this order,
following each component's README for details:

1. **PostgreSQL** — [infrastructure/components/postgresql](infrastructure/components/postgresql/README.md)
2. **Redis** — [infrastructure/components/redis](infrastructure/components/redis/README.md)
3. **Vault** — [infrastructure/components/vault](infrastructure/components/vault/README.md):
   `scripts/start.sh --configure` initialises, unseals and loads the secrets of every service
4. **ScyllaDB** — [infrastructure/components/scylladb](infrastructure/components/scylladb/README.md), then its
   `scripts/init.sh`
5. **Kafka and Debezium** — [infrastructure/components/kafka](infrastructure/components/kafka/README.md): start the
   stack, run `scripts/create-topics.sh`, then `scripts/register-connectors.sh` once the services have created their
   outbox tables (see the [relay runbook](infrastructure/components/kafka/docs/runbooks/relay.md))

Run the infrastructure from the main checkout only: container names are fixed, and its `data/` folders hold the state.

### 2. Services

Each service reads a gitignored `.env` in its folder; at least `VAULT_TOKEN` from
`infrastructure/components/vault/.vault-init` is needed. Build and start them in this order:

```bash
# from services/<name>
./mvnw -DskipTests package
java -jar target/<name>-0.0.1-SNAPSHOT.jar                     # service-registry, api-gateway
java -jar <name>-start/target/<name>-start-0.0.1-SNAPSHOT.jar  # identity-access (identityaccess-start), profile, message
```

1. `service-registry` — dashboard at <http://localhost:5000>
2. `api-gateway` — <http://localhost:5001>
3. `identity-access`, `profile`, `message`

Clients talk only to the gateway: `http://localhost:5001/api/v1/...` and `ws://localhost:5001/api/v1/ws`.

### 3. Web client

```bash
cd frontend
cp .env.example .env.local   # set VITE_STORAGE_PUBLIC_URL to the bucket's public address
npm install
npm run dev                  # http://localhost:5100, proxies /api to the gateway
```

### Port scheme

Spring services take ports upward from 5000. Shared infrastructure keeps its default port; infrastructure owned by one
service uses its default port plus that service's offset from 5000 (for example the message ScyllaDB on
9042 + 4 = 9046).

## Testing

```bash
cd services/<name>
./mvnw test
```

Unit tests cover the core use cases; adapter tests run against real dependencies with Testcontainers; ArchUnit tests
hold the module and package rules. The message service has also been run end to end through the gateway against the
real infrastructure: accounts, guilds, attachments on R2, socket events, typing, presence and CORS.

## Documentation

- [identity-access](services/identity-access/README.md): accounts, tokens and sessions, verification, throttling
- [Profile service](services/profile/README.md): run guide, image upload flow, account deletion
- [Message service](services/message/README.md): run guide, realtime protocol, events and client duties
- [Message HTTP contract](specs/archive/015-message-next-rebuild/contracts-http.md) (as designed; the live contract is the OpenAPI below)
- [API gateway](services/api-gateway/README.MD): routes, CORS, rate limiting, client address behind a proxy
- [Service registry](services/service-registry/README.md)
- [Kafka runbooks](infrastructure/components/kafka/docs/runbooks/): bootstrap, topics, CDC relay, reset
- [`specs/`](specs/README.md): how changes are planned; [`specs/archive/`](specs/archive/) holds the frozen specs 001-015
- API documentation while the services run: Swagger UI at `/swagger-ui.html` and OpenAPI at `/v3/api-docs` on
  identity-access (5002), profile (5003) and message (5004)
