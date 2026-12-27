# profile

User profiles: a display name, a bio, an avatar and a banner. Images go from the client straight to Cloudflare R2 with a
presigned upload; the service only hands out the ticket, checks the stored file and points the profile at it. When an
account is closed in `identity-access`, the profile and its images are removed.

It was rebuilt in specs [012](../../specs/012-profile-next-rebuild/) (service) and
[014](../../specs/014-profile-image-core-redesign/) (image upload redesign).

## Contents

- [Run](#run)
- [Configuration](#configuration)
- [Layout](#layout)
- [HTTP](#http)
- [Changing an image](#changing-an-image)
- [Account deletion](#account-deletion)
- [Storage and clean-up](#storage-and-clean-up)
- [Errors](#errors)
- [Tests](#tests)

## Run

Infrastructure runs from the main checkout (`infrastructure/components/*`): PostgreSQL, Vault, and Kafka with the
identity-access relay (connector `identity-access-outbox`), so that the account-deleted notice reaches the service. The
topics `identityaccess.user.v1` and `identityaccess.user.v1.profile.dlt` come from
`infrastructure/components/kafka/scripts/create-topics.sh`.

Vault must hold:

| Path | Keys | Shared with |
|---|---|---|
| `secret/common/jwt/rs256` | `public-key` | every service; identity-access signs with the private key |
| `secret/common/storage` | `storage.account-id`, `storage.bucket`, `storage.access-key`, `storage.secret-key` | message |

Create `.env` here (gitignored; it is read when the service starts from this folder):

```properties
VAULT_TOKEN=<VAULT_TOKEN from infrastructure/components/vault/.vault-init>
PROFILE_PUBLIC_BASE_URL=<public address of the R2 bucket, for example its r2.dev URL>
```

Then:

```bash
./mvnw -DskipTests package
java -jar profile-start/target/profile-start-0.0.1-SNAPSHOT.jar
```

The service listens on 5003 and registers as `PROFILE`; clients reach it through the gateway at
`/api/v1/profiles/**`. Flyway creates the Postgres schema `profile`. The service does not start without the token public
key from Vault or without `PROFILE_PUBLIC_BASE_URL`.

## Configuration

Environment variables, all optional except where noted:

| Variable | Default | Meaning |
|---|---|---|
| `PROFILE_SERVER_PORT` | `5003` | HTTP port |
| `PROFILE_DB_URL` | `jdbc:postgresql://localhost:5432/chatter?currentSchema=profile` | PostgreSQL |
| `PROFILE_DB_USERNAME`, `PROFILE_DB_PASSWORD` | `admin`, `123456` | PostgreSQL login |
| `PROFILE_KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka |
| `PROFILE_PUBLIC_BASE_URL` | — (**required**) | Address images are served at |
| `VAULT_TOKEN` | — (**required**) | Vault token |
| `VAULT_SCHEME`, `VAULT_HOST`, `VAULT_PORT` | `http`, `localhost`, `8200` | Vault address |
| `EUREKA_DEFAULT_ZONE` | `http://localhost:5000/eureka` | Service registry |
| `EUREKA_INSTANCE_HOSTNAME` | `localhost` | Host name registered with Eureka |
| `PREFERRED_NETWORKS` | `127.0.0.1` | Address registered when the host has several |

Image rules and timings live under `profile.images.*` in `profile-start/src/main/resources/application.yml`:

| Setting | Default |
|---|---|
| `max-bytes.avatar`, `max-bytes.banner` | 10 MB, 10 MB |
| `max-dimension.avatar`, `max-dimension.banner` | 1024 px, 2048 px |
| `allowed-formats` | `jpg`, `png`, `webp` |
| `ticket-lifetime` | 5 minutes |
| `grace` (how long an expired ticket's key is left alone) | 10 minutes |
| `sweep.interval`, `sweep.batch-size`, `sweep.retry-delay` | 1 minute, 100, 5 minutes |

Kafka retries a failing notice in place (`profile.messaging.retry`: 1 s, doubling, at most 30 s apart, for 2 minutes)
before sending it to the dead-letter topic.

## Layout

- `profile-core`: models, use cases and ports, with no framework code
- `profile-infrastructure`: adapters (JDBC, R2 through the AWS S3 SDK), security, Flyway migrations, policies
- `profile-presentation`: REST controllers, error mapping, the Kafka listener, the sweep scheduler
- `profile-start`: application and configuration

ArchUnit tests hold these boundaries and map every port to its one adapter.

## HTTP

Base path `/api/v1/profiles`. Every route needs `Authorization: Bearer <access token>` from identity-access. A write
always applies to the token's subject: no path or body field can name another user. Ids are strings. OpenAPI at
`/v3/api-docs` and Swagger UI at `/swagger-ui.html` (both public).

| Method and path | Body | Success | Notable errors |
|---|---|---|---|
| `GET /@me` | — | 200 `Profile` | 401 |
| `GET /{userId}` | — | 200 `Profile`; defaults when the user never saved anything | 400 `userId` not a positive whole number |
| `GET ?ids=1,2,3` | — | 200 `[Profile]`, see [batch read](#batch-read) | 400 a bad id, none, or more than 100 |
| `PATCH /@me` | `{displayName?, bio?}` | 204; a missing or `null` field is unchanged | 400 `validation_failed` |
| `POST /@me/images/{slot}/upload` | `{contentType, sizeBytes}` | 200 `UploadTicket` | 400, 422 `image_rejected`, 503 |
| `POST /@me/images/commit` | `{imageId}` | 200 `CommitResult` | 404, 409, 410, 422, 503 |
| `DELETE /@me/images/{slot}` | — | 204, also when the slot is empty | |

`{slot}` is `avatar` or `banner`; any other value matches no route.

**Profile.** Every field is always present:

```json
{
  "userId": "123456789",
  "displayName": "Mine",
  "bio": "Hello",
  "avatarUrl": "https://<public-base-url>/profiles/123456789/avatar/0197aaab-0000-7000-8000-000000000001",
  "bannerUrl": null,
  "createdAt": "2026-11-25T10:00:00Z",
  "updatedAt": "2026-11-25T10:05:00Z"
}
```

A profile that was never saved reads as `""` for the text fields and `null` for the rest.

<a id="batch-read"></a>**Batch read.** `GET /api/v1/profiles?ids=…` reads up to 100 profiles in one request and one
query, for example a page of guild members. `ids` is comma-separated (`ids=1,2`) or repeated (`ids=1&ids=2`). The
answer is a JSON array of `Profile`, one per distinct id, in the order each id first appears; a repeated id is read
once and counts once toward the limit. A user who never saved anything reads as defaults, as with `GET /{userId}`, so
every id asked for has an entry. A missing or empty `ids`, any id that is not a positive whole number, or more than 100
distinct ids is a `400 validation_failed` with `errors[0].field` = `ids`.

**Text rules**, after trimming, counting what a person sees (a family emoji or an accented letter is one character):

| Field | Rule |
|---|---|
| `displayName` | 1 to 32 characters; blank is refused |
| `bio` | at most 190 characters; `""` clears it |

Neither may contain control characters (a line break is one) or invisible format characters; the joiners used in emoji
are allowed.

## Changing an image

```mermaid
sequenceDiagram
    participant C as Client
    participant P as profile
    participant R as Cloudflare R2
    C->>P: POST /@me/images/avatar/upload {contentType, sizeBytes}
    P-->>C: 200 {imageId, uploadUrl, method, headers, expiresAt}
    C->>R: PUT uploadUrl (file, exactly the given headers)
    R-->>C: 200
    C->>P: POST /@me/images/commit {imageId}
    P->>R: read the first bytes
    P-->>C: 200 {slot, outcome, imageId, imageUrl}
```

1. **Ticket.** The service checks the declared type and size against the slot's rules and answers with a presigned
   `PUT`. A ticket lives 5 minutes; a user may hold several at once.
2. **Upload.** Send `method` to `uploadUrl` with every entry of `headers` and the file as the raw body. The file must be
   exactly `sizeBytes` long. A ticket creates its file once and can never overwrite it. Browser uploads need a CORS rule
   on the bucket.
3. **Commit.** The service reads the first bytes of the stored file and judges the format and dimensions from them, not
   from what the client declared. On success the profile points at the new image and the caller's other tickets for
   the slot are retired.

`outcome` is `applied`, or `already_applied` when the image is already the slot's, so a commit can be repeated safely.

| Commit answer | Meaning | What the client does |
|---|---|---|
| 409 `upload_incomplete` | The file has not arrived | Finish the upload, then commit again |
| 410 `upload_expired` | The ticket expired | Ask for a new ticket |
| 422 `image_rejected` | The file is not acceptable; the ticket is gone and the file is deleted once the ticket would have closed | Choose another file |
| 404 `not_found` | No such ticket for this caller | Ask for a new ticket |
| 503 `service_unavailable` | Storage could not be reached; nothing changed | Commit again later |

An expired ticket answers 410 until the sweeper has cleaned it up (10 minutes after expiry by default), then 404.
`DELETE /@me/images/{slot}` empties the slot but does not cancel open tickets.

## Account deletion

identity-access writes the `UserSoftDeleted` notice to its outbox; Debezium publishes it to `identityaccess.user.v1`
with the user id as key:

```json
{ "eventId": "…", "userId": "123456789", "occurredAt": "2026-11-25T10:00:00Z" }
```

The service (consumer group `profile`) deletes the profile row, retires both images and every open ticket of the user in
one transaction. No storage call is made there, so an R2 outage never fails the notice, and a repeated notice finds
nothing left to do. A notice that cannot be read, or still fails after the retries, goes to
`identityaccess.user.v1.profile.dlt` on the same partition, and later notices keep flowing.

## Storage and clean-up

Images are stored in the bucket shared by all services under:

```text
profiles/{userId}/{slot}/{imageId}
```

and shown at `{PROFILE_PUBLIC_BASE_URL}/profiles/{userId}/{slot}/{imageId}`. An image id never changes the bytes behind
it, so every address can be cached for good; a replaced image is a new address.

Tables in the `profile` schema:

| Table | Holds |
|---|---|
| `profile` | one row per user who saved something: display name, bio, `avatar_image_id`, `banner_image_id` |
| `pending_upload` | every key the service authorized or retired, until it is deleted or is a profile's image with a closed ticket |

The commit path never deletes from storage; only the sweeper and an image removal do. A key that stops being wanted (a refused file, a replaced or removed image,
an abandoned ticket) gets a `delete_after` time in `pending_upload`, and the sweeper, every minute, deletes due keys in
batches and retries a failed delete 5 minutes later. The grace period keeps a slow upload from being deleted while it
is still under way.

A signed upload address cannot be revoked, so a file deleted early could be sent again and never be found. No row is
therefore due before `ticket_closed_at`, the ticket's expiry plus the grace (15 minutes after it was issued by default).
The row of a committed image stays until then too; the sweeper finds the profile holding the image and removes only the
row. `DELETE /@me/images/{slot}` still deletes the file at once, and the sweeper deletes it again after the close.

## Errors

Same body as identity-access and message; `errors` appears only with field details:

```json
{
  "status": 400,
  "code": "validation_failed",
  "message": "The request contains invalid values.",
  "timestamp": "2026-11-25T10:00:00Z",
  "errors": [{ "field": "displayName", "message": "Display name must be 1 to 32 characters." }]
}
```

| Status | Code | When |
|---|---|---|
| 400 | `validation_failed` | text rule broken, bad `userId` or `ids`, missing or non-positive ticket fields |
| 400 | `malformed_request` | unreadable body |
| 401 | `unauthenticated` | missing, expired or badly signed token |
| 404 | `not_found` | unknown path or slot, unknown ticket |
| 405 | `method_not_allowed` | wrong HTTP method |
| 409 | `upload_incomplete` | commit before the file arrived |
| 410 | `upload_expired` | commit after the ticket expired |
| 415 | `unsupported_media_type` | body is not JSON |
| 422 | `image_rejected` | type, size, dimensions or an unreadable file; `errors[0].field` is `image` |
| 500 | `internal_error` | anything unexpected |
| 503 | `service_unavailable` | storage unreachable or not configured |

## Tests

```bash
./mvnw test
```

- Unit tests for the models (display name, bio, image ids and paths) and every use case
- Web tests for the controllers and error mapping
- Repository tests against PostgreSQL, and a contract test of the S3 client against an S3 emulator
- Start-up and end-to-end flows of the whole service against PostgreSQL 17 and Kafka: profile save and read, image
  upload and commit, account deletion through the topic

Containers come from Testcontainers, so Docker must be running; Vault and Eureka are switched off in tests.
- ArchUnit rules for the module, package and logging boundaries
