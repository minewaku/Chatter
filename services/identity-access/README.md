# identity-access

Accounts and sign-in for Chatter: registration with email verification, authentication, sessions with rotating refresh
tokens, account changes (password, username, email) and account closure. It issues the RS256 access tokens every other
service validates, and announces closed accounts on Kafka through a transactional outbox.

It was built in specs [001](../../specs/001-email-verification-core/) to
[011](../../specs/011-refresh-cookie-transport/) and [013](../../specs/013-account-deleted-outbox/).

## Contents

- [Run](#run)
- [Configuration](#configuration)
- [Layout](#layout)
- [HTTP](#http)
- [Tokens and sessions](#tokens-and-sessions)
- [Email verification and email change](#email-verification-and-email-change)
- [Account closure](#account-closure)
- [Abuse throttling](#abuse-throttling)
- [Resilience](#resilience)
- [Errors](#errors)
- [Tests](#tests)

## Run

Infrastructure runs from the main checkout (`infrastructure/components/*`): PostgreSQL (with `wal_level=logical`),
Redis, Vault, and Kafka with the Debezium connector `identity-access-outbox`
(see the [relay runbook](../../infrastructure/components/kafka/docs/runbooks/relay.md)).

Vault must hold:

| Path | Keys | Shared with |
|---|---|---|
| `secret/common/jwt/rs256` | `private-key`, `public-key` | every service reads `public-key` |
| `secret/identityaccess` | `mail.username`, `mail.password` | — |
| `secret/common/gateway` | `gateway.public-base-url` (used in mailed links) | every service |

`infrastructure/components/vault/scripts/generate-keys.sh` creates the key pair and `configure-secrets.sh` loads the
values.

Create `.env` here (gitignored; it is read when the service starts from this folder). The checked-in variable names are
listed under [Configuration](#configuration); at least:

```properties
VAULT_TOKEN=<VAULT_TOKEN from infrastructure/components/vault/.vault-init>
IDENTITY_ACCESS_REDIS_USERNAME=<REDIS_USERNAME from infrastructure/components/redis/.env>
IDENTITY_ACCESS_REDIS_PASSWORD=<REDIS_PASSWORD from the same file>
```

Then:

```bash
./mvnw -DskipTests package
java -jar identityaccess-start/target/identityaccess-start-0.0.1-SNAPSHOT.jar
```

The service listens on 5002 and registers as `IDENTITY-ACCESS`; clients reach it through the gateway. Flyway creates
the Postgres schema `identity_access`. The service does not start without the signing keys from Vault.

API documentation: Swagger UI at <http://localhost:5002/swagger-ui.html>, OpenAPI at `/v3/api-docs`.

For plain-HTTP local development, the refresh cookie needs `identity-access.web.refresh-cookie.secure=false`;
otherwise browsers do not send it back over `http://`.

## Configuration

Environment variables:

| Variable | Default | Meaning |
|---|---|---|
| `IDENTITY_ACCESS_SERVER_PORT` | `5002` | HTTP port |
| `IDENTITY_ACCESS_SNOWFLAKE_WORKER_ID` | `0` | Snowflake worker id for user ids; unique per running instance |
| `IDENTITY_ACCESS_DB_URL` | `jdbc:postgresql://localhost:5432/chatter?currentSchema=identity_access` | PostgreSQL |
| `IDENTITY_ACCESS_DB_USERNAME`, `IDENTITY_ACCESS_DB_PASSWORD` | `admin`, `123456` | PostgreSQL login |
| `IDENTITY_ACCESS_REDIS_HOST`, `IDENTITY_ACCESS_REDIS_PORT` | `localhost`, `6379` | Redis |
| `IDENTITY_ACCESS_REDIS_USERNAME`, `IDENTITY_ACCESS_REDIS_PASSWORD` | `admin`, `123456` | Redis login |
| `IDENTITY_ACCESS_MAIL_HOST`, `IDENTITY_ACCESS_MAIL_PORT` | `smtp.gmail.com`, `465` | SMTP server |
| `IDENTITY_ACCESS_MAIL_AUTH`, `IDENTITY_ACCESS_MAIL_SSL` | `true`, `true` | SMTP login and TLS |
| `IDENTITY_ACCESS_MAIL_FROM` | the mail user name | Sender address |
| `VAULT_TOKEN` | — (**required**) | Vault token |
| `VAULT_SCHEME`, `VAULT_HOST`, `VAULT_PORT` | `http`, `localhost`, `8200` | Vault address |
| `EUREKA_DEFAULT_ZONE` | `http://localhost:5000/eureka` | Service registry |
| `EUREKA_INSTANCE_HOSTNAME`, `PREFERRED_NETWORKS` | `localhost`, `127.0.0.1` | Address registered with Eureka |

To test without sending real mail, point `IDENTITY_ACCESS_MAIL_HOST` and `IDENTITY_ACCESS_MAIL_PORT` at Mailpit
(`localhost`, `1025`, with `IDENTITY_ACCESS_MAIL_AUTH=false` and `IDENTITY_ACCESS_MAIL_SSL=false`) and read the mail at
<http://localhost:8025>.

Other settings live under `identity-access.*` in `identityaccess-start/src/main/resources/application.yml`:

| Setting | Default |
|---|---|
| `security.jwt.access-token-ttl` | 15 minutes |
| `security.jwt.issuer`, `security.jwt.audience` | `identity-access`, `chatter` |
| `session.lifetime` (refresh token and cookie) | 30 days |
| `web.refresh-cookie.name`, `.path`, `.secure` | `refresh_token`, `/api/v1/auth`, `true` |
| `throttle.*` | see [Abuse throttling](#abuse-throttling) |
| `resilience.mail`, `resilience.session-store` | see [Resilience](#resilience) |
| `redis.key-prefix` | `identity-access:` |

## Layout

- `identityaccess-core`: models, use cases and ports, with no framework code; one package per capability
  (`authentication`, `emailverification`, `session`, `user`, …)
- `identityaccess-infrastructure`: adapters (JDBC, Redis with Lua scripts, mail with Thymeleaf templates, Argon2 via
  Password4j, JWT via Nimbus), security, Flyway migrations, throttling and circuit breakers
- `identityaccess-presentation`: REST controllers, DTOs, error mapping, OpenAPI
- `identityaccess-start`: application and configuration

ArchUnit tests hold these boundaries.

Storage:

| Where | What |
|---|---|
| PostgreSQL `identity_access.user_account` | accounts: email, username, birthday, status, Argon2 hash and salt |
| PostgreSQL `identity_access.outbox` | events to publish; each row is inserted and deleted in the same transaction |
| PostgreSQL `identity_access.relay_heartbeat` | keeps the Debezium replication slot moving while nothing else is written |
| Redis `identity-access:*` | sessions, refresh token digests, revocation entries, verification tokens, throttle counters |

## HTTP

Routes marked **public** need no token; every other route needs `Authorization: Bearer <access token>` and acts on the
token's subject.

### Authentication

| Method and path | Body | Success | Notable errors |
|---|---|---|---|
| `POST /api/v1/auth/register` **public** | `{email, username, birthday, password}` | 201 `{userId, verificationMailSent}` | 409 `account_already_exists`, 409 `verification_pending` |
| `POST /api/v1/auth/authenticate` **public** | `{email, password}` | 200 `{accessToken}` and the refresh cookie | 401 `authentication_failed`, 429 |
| `POST /api/v1/auth/refresh` **public** | refresh cookie | 200 `{accessToken}` and a new refresh cookie | 401 `authentication_failed` |
| `POST /api/v1/auth/logout` **public** | refresh cookie | 204, also when there was nothing to sign out; the cookie is cleared | |

`verificationMailSent` is `false` when the account was created but the mail could not go out; ask for a resend later.

### Email verification

| Method and path | Body | Success | Notable errors |
|---|---|---|---|
| `POST /api/v1/auth/verification/resend` **public** | `{email}` | 202, whether or not the address has an account | 429, 503 `mail_unavailable` |
| `GET /api/v1/auth/verification/confirm?token=` **public** | — | 200 `{status: "verified" \| "already_verified"}` | 400 `invalid_or_expired_token` |

### Password reset

| Method and path | Body | Success | Notable errors |
|---|---|---|---|
| `POST /api/v1/auth/password-reset/request` **public** | `{email}` | 202, whether or not the address has an account | 429 |
| `POST /api/v1/auth/password-reset/confirm` **public** | `{token, newPassword}` | 204; signs out every session | 400 `invalid_or_expired_token` |

### Account

| Method and path | Body | Success | Notable errors |
|---|---|---|---|
| `PUT /api/v1/users/@me/password` | `{currentPassword, newPassword}` | 204; signs out every session | 403 `reauthentication_failed`, 409 `password_unchanged` |
| `PUT /api/v1/users/@me/username` | `{username}` | 204 | 409 `username_unchanged` |
| `POST /api/v1/users/@me/email-change` | `{newEmail, currentPassword}` | 202; a link goes to the new address | 403, 409 `email_unchanged`, 429 |
| `GET /api/v1/users/email-change/confirm?token=` **public** | — | 200 `{status: "confirmed" \| "already_confirmed"}` | 400 `invalid_or_expired_token` |
| `POST /api/v1/users/@me/close` | `{currentPassword}` | 204; signs out every session | 403 `reauthentication_failed` |

### Sessions

| Method and path | Body | Success | Notable errors |
|---|---|---|---|
| `GET /api/v1/sessions` | — | 200 `[{sessionId, deviceInfo, issuedAt, expiresAt, lastUsedAt, revokedAt}]` | |
| `POST /api/v1/sessions/{sessionId}/revoke` | `{currentPassword}` | 204 | 403, 404 `session_not_found` |
| `POST /api/v1/sessions/revoke-others` | `{currentPassword}` | 200 `{revokedCount}` | 403 |

`deviceInfo` is a short label read from the `User-Agent` at sign-in.

### Input rules

| Field | Rule |
|---|---|
| `email` | a valid address, at most 254 characters; compared case-insensitively |
| `username` | at most 32 characters: letters, digits, `_` and `.`; starts and ends with a letter, digit or `_`; no `..` |
| `birthday` | `YYYY-MM-DD`, in the past, at most 150 years ago |
| `password` | 8 to 128 characters with an upper-case letter, a lower-case letter, a digit and one of `#?!@$%^&*-` |

## Tokens and sessions

```mermaid
sequenceDiagram
    participant C as Client
    participant I as identity-access
    participant R as Redis
    C->>I: POST /auth/authenticate
    I->>R: create session (digest of refresh token)
    I-->>C: accessToken (15 min) + refresh_token cookie (30 days)
    C->>I: POST /auth/refresh (cookie)
    I->>R: rotate: new digest, old one kept as "replaced"
    I-->>C: new accessToken + new cookie
    C->>I: POST /auth/refresh (an old cookie)
    I->>R: replaced digest found: revoke the session
    I-->>C: 401 authentication_failed
```

- **Access token.** An RS256 JWT with `iss` `identity-access`, `aud` `chatter`, `sub` (user id), `email` and `sid`
  (session id), valid 15 minutes. Other services check it with the public key from Vault.
- **Refresh token.** A random value sent only as an `HttpOnly`, `SameSite=Strict` cookie scoped to `/api/v1/auth`;
  Redis keeps only its SHA-256 digest. Every refresh replaces it (rotation), and each Redis Lua script makes the check
  and the change in one step, so of two concurrent refreshes with one token at most one succeeds.
- **Reuse detection.** A replaced token is remembered. Presenting it again means it was copied, so the whole session is
  revoked.
- **Revocation.** Revoking a session writes an entry that this service checks on every request, so the session's access
  tokens stop working here at once rather than when they expire. Changing the password or closing the account revokes
  every session.

## Email verification and email change

- A new account starts as `PENDING_VERIFICATION`; signing in to it fails with `authentication_failed`. Registration mails a link to
  `{gateway.public-base-url}/verify-email/confirm?token=…`; the token lives 24 hours and Redis keeps only its
  digest. The link opens a page of the web client, which calls `GET /api/v1/auth/verification/confirm` and shows the
  outcome; that call makes the account `ACTIVE`.
- Registering again with the address of a pending account answers `409 verification_pending`; ask for a resend instead.
  A resend answers 202 for every well-formed address and mails only a pending account, so it does not tell whether the
  address has an account.
- An email change keeps the current address until the link mailed to the new address is opened. That link is
  `{gateway.public-base-url}/email-change/confirm?token=…`, a web client page that calls
  `GET /api/v1/users/email-change/confirm`. The password is checked
  before anything else, so a caller who cannot prove it learns nothing about which addresses are taken.

Every mailed token is 256 random bits; Redis keeps only its digest, under a key family of its own per purpose, so a token
of one purpose never works for another.

Mail is rendered from the Thymeleaf templates in `identityaccess-infrastructure/src/main/resources/templates/`
(Ink & Volt look; tables and inline styles only, so mail clients keep it). The public base URL must serve the web
client (which proxies `/api` to the gateway); the page paths are `confirm-path`,
`email-change-confirm-path` and `password-reset-path` under `identity-access.verification.mail`, and they must match `frontend/src/shared/paths.ts`.

## Password reset

- A request mails `{gateway.public-base-url}/reset-password?token=…` to an `ACTIVE` account. Every well-formed address
  gets the same 202, also when there is no account, when it is pending, locked or suspended, or when the mail fails.
- The link opens a web client page that asks for the new password and posts it with the token; opening the link alone
  changes nothing. The token lives 1 hour and works once. A newer request, a password change or an email change makes it
  useless; a password that breaks the rules does not use it up.
- A reset signs out every session, drops a pending email change and clears the sign-in throttle of the address
  and the password-confirmation throttle of the account.

## Account closure

`POST /users/@me/close` marks the account `DELETED`, revokes every session and pending email change, and, in the same
transaction, writes the `UserSoftDeleted` event to the outbox. Debezium publishes it to `identityaccess.user.v1` with the
user id as key and headers `id` and `eventType`:

```json
{ "eventId": "…", "userId": "123456789", "occurredAt": "2026-11-25T10:00:00Z" }
```

The profile service consumes it and removes the user's profile and images.

## Abuse throttling

Counters live in Redis, per subject (the email address, or the user for signed-in calls). A refused call answers
`429 too_many_attempts` with `Retry-After` in seconds.

| Action | Limit |
|---|---|
| Sign-in | 5 attempts per 15 minutes per address; a successful sign-in clears the counter |
| Password re-confirmation (password, email change, close, session revocation) | 5 per 15 minutes |
| Verification resend | 1 per minute and 5 per hour |
| Email change request | 3 per hour |
| Password reset request | 1 per minute and 5 per hour |

## Resilience

Mail and the session store (Redis) each run behind a Resilience4j circuit breaker:

| Breaker | Opens when | Stays open |
|---|---|---|
| `mail` | 50 % of the last 10 calls failed (at least 5 calls) | 30 s, then 2 trial calls |
| `session-store` | 50 % of the last 20 calls failed (at least 10 calls) | 10 s, then 3 trial calls |

While a breaker is open, calls fail at once: mail with `503 mail_unavailable` and `Retry-After: 30`, session checks with
`503 service_unavailable`. Session checks fail closed: an unreadable revocation entry never lets a request through.
Redis commands time out after 1 second. `/actuator/health` reports an open breaker as `DEGRADED` with HTTP 200, so the
instance stays in service.

## Errors

Every error has the same body; `errors` appears only with field details:

```json
{
  "status": 400,
  "code": "validation_failed",
  "message": "The request contains invalid values.",
  "timestamp": "2026-11-25T10:00:00Z",
  "errors": [{ "field": "password", "message": "must be at least 8 characters with …" }]
}
```

| Status | Code | When |
|---|---|---|
| 400 | `validation_failed` | a field breaks its rule |
| 400 | `malformed_request` | unreadable body |
| 400 | `invalid_or_expired_token` | verification, email-change or password-reset link is wrong, used or expired |
| 401 | `unauthenticated` | missing, expired or badly signed access token, or one whose session was revoked |
| 401 | `session_unusable` | `revoke-others` called from a session that is no longer usable |
| 401 | `authentication_failed` | wrong email or password, an unverified or closed account, an unknown or reused refresh token |
| 403 | `reauthentication_failed` | wrong current password |
| 403 | `account_inaccessible` | the account's state does not allow the change, or the account is gone |
| 403 | `forbidden` | access denied |
| 404 | `session_not_found`, `not_found` | unknown session or path |
| 405 | `method_not_allowed` | wrong HTTP method |
| 409 | `account_already_exists`, `verification_pending` | registration conflicts |
| 409 | `password_unchanged`, `username_unchanged`, `email_unchanged` | the new value equals the current one |
| 415 | `unsupported_media_type` | body is not JSON |
| 429 | `too_many_attempts` | throttled; see `Retry-After` |
| 500 | `internal_error` | anything unexpected |
| 503 | `service_unavailable`, `mail_unavailable` | Redis or mail unreachable |

Messages are fixed and never echo submitted values.

## Tests

```bash
./mvnw test
```

- Unit tests for the models and use cases in `identityaccess-core`
- Adapter tests against PostgreSQL 17, Redis and Vault in containers (Testcontainers; Docker must be running)
- End-to-end tests of the running service: registration, sessions and their management, email change, password reset, account changes
  and the deletion announcement, throttling, mail and Redis outages, token audience, the public-route allow list,
  OpenAPI, and checks that no secret ends up in logs or responses
- ArchUnit rules for the module and package boundaries
