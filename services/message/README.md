# message

Guilds, channels, members and invites; messages with attachments; guild icons; realtime delivery over one WebSocket
per client, with typing and presence. It replaced the earlier Cloudinary-based message service. The design notes it was
built from are in spec [015](../../specs/archive/015-message-next-rebuild/) (research.md); they predate typing and presence.

## Run

Infrastructure runs from the main checkout (`infrastructure/components/*`): PostgreSQL, Redis, Vault, Kafka with the
Debezium connector `message-outbox`, and the message ScyllaDB (`infrastructure/components/scylladb`, then its
`scripts/init.sh`).

Create `.env` here (gitignored):

```properties
MESSAGE_SCYLLA_USERNAME=<SCYLLA_USERNAME from infrastructure/components/scylladb/.env>
MESSAGE_SCYLLA_PASSWORD=<SCYLLA_PASSWORD from the same file>
VAULT_TOKEN=<VAULT_TOKEN from infrastructure/components/vault/.vault-init>
```

Then:

```bash
./mvnw -DskipTests package
java -jar message-start/target/message-start-0.0.1-SNAPSHOT.jar
```

The service listens on 5004 and registers as `MESSAGE`; clients reach it through the gateway. Flyway creates the
Postgres schema `message`; the service creates its Scylla tables at start-up. Every running instance needs its own
`MESSAGE_WORKER_ID` (0–1023).

## Layout

- `message-core`: models, use cases and ports; two contexts, `guild` and `message`, which talk only through their `api`
  packages
- `message-infrastructure`: adapters (`adapter/outbound/<capability>/<role>/<technology>`), security, policies
- `message-presentation`: REST controllers, error mapping, schedulers, the realtime socket
- `message-start`: application, configuration, Vault key loading

The ArchUnit tests in `message-infrastructure` and `message-presentation` hold these rules, and every port to its one
adapter.

## HTTP

The guild, channel, invite, member, message and attachment routes are listed in
[contracts-http.md](../../specs/archive/015-message-next-rebuild/contracts-http.md). The running service describes every
route at `/v3/api-docs` (OpenAPI) and `/swagger-ui.html`, both public. Added since:

| Method and path | Who | Success | Notable errors |
|---|---|---|---|
| `POST /api/v1/channels/{channelId}/typing` | member | 204; the guild receives `TYPING_START` at most once per 5 s per user and channel | 403 |
| `GET /api/v1/guilds/{guildId}/presences` | member | 200 `[{userId, status:"online"}]`, by user id; a member not listed is offline | 403 |
| `PUT /api/v1/channels/{channelId}/messages/{messageId}/reactions/{emoji}/@me` | member | 204, also when the caller had already reacted so | 400 not a single emoji, or a 21st different one; 403; 404 message |
| `DELETE …/reactions/{emoji}/@me` | member | 204, also when there was nothing to remove | 400, 403, 404 message |
| `DELETE …/reactions/{emoji}/{userId}` | guild owner | 204, also when there was nothing to remove | 400, 403, 404 message |
| `GET …/reactions/{emoji}?after=<userId>&limit=<1-100, default 25>` | member | 200 `[{userId}]`, by user id | 400, 403, 404 message |

`{emoji}` is one URL-encoded Unicode emoji. Every message in history carries `reactions: [{emoji, count, me}]`, ordered
by each emoji's first reaction and empty when there are none; `me` tells whether the reader is among them. Deleting a
message or a channel deletes its reactions; leaving a guild keeps them.

## Realtime

One socket per client at `/api/v1/ws`. Every frame is `{"op", "t", "d"}`; `t` is set on `DISPATCH` only; ids are
strings.

1. The server sends `HELLO {heartbeatInterval}`.
2. The client sends `IDENTIFY {token}` (its access token) within 10 s; the server answers `READY {userId, guildIds}`.
3. The client sends `HEARTBEAT {}` every `heartbeatInterval`; the server answers `HEARTBEAT_ACK`.

Close codes: `4001` not identified in time, `4002` invalid token, `4003` no heartbeat for 60 s, `4004` malformed frame,
`4005` reading too slowly.

The server sends the events of every guild the user belongs to:

| `t` | `d` |
|---|---|
| `MESSAGE_CREATE`, `MESSAGE_UPDATE` | the message as history returns it, plus `guildId`; `MESSAGE_CREATE` also the sender's `nonce`. `reactions` is empty on `MESSAGE_CREATE` and absent on `MESSAGE_UPDATE`: an edit does not change them |
| `MESSAGE_DELETE` | `{guildId, channelId, messageId}` |
| `MESSAGE_REACTION_ADD`, `MESSAGE_REACTION_REMOVE` | `{guildId, channelId, messageId, userId, emoji}`; only when the reaction was not there before, or was |
| `GUILD_CREATE` | the guild with its channels: the user created or joined it |
| `GUILD_UPDATE` | the guild without channels |
| `GUILD_DELETE` | `{guildId, reason}`: `DELETED`, `LEFT`, `KICKED` or `BANNED`; nothing more of that guild follows |
| `CHANNEL_CREATE`, `CHANNEL_UPDATE` | the channel |
| `CHANNEL_DELETE` | `{guildId, channelId}` |
| `GUILD_MEMBER_ADD`, `GUILD_MEMBER_REMOVE` | `{guildId, userId, joinedAt, owner}`, `{guildId, userId}` |
| `TYPING_START` | `{guildId, channelId, userId, timestamp}` |
| `PRESENCE_UPDATE` | `{userId, status}`, `online` or `offline`; once per session however many guilds it shares with the user |

Client duties:

- Reconnect with backoff (1 s, 2 s, 4 s … capped at 30 s, with jitter); after `READY`, read each open channel with
  `GET .../messages?after=<newest id seen>` until a page comes back short. Message events are best effort; guild events
  are not lost. Also reload the page each open channel shows: `after=` does not bring reactions to older messages.
- Reactions: on `MESSAGE_REACTION_ADD` and `_REMOVE` change that emoji's count by one, and `me` when `userId` is the
  user. On `MESSAGE_UPDATE` keep the reactions already known.
- Typing: call `POST .../typing` when the user starts typing and every 8 s while they go on. Show someone as typing for
  10 s after their latest `TYPING_START`, and stop at their `MESSAGE_CREATE` in that channel.
- Presence: read `GET /guilds/{guildId}/presences` when opening a guild, then follow `PRESENCE_UPDATE`. A user is online
  while any of their sockets is identified and heartbeating; a socket that vanishes without closing counts for up to
  90 s (`message.presence.session-lifetime`) plus one sweep.

How it runs between instances: every instance reads `message.message.v1` and `message.guild.v1` in full and sends each
event to its own sockets. To do so each start of an instance is its own consumer group, `message-realtime-<uuid>`,
beginning at the end of the topics; after a Kafka outage it goes on from where it was, and Kafka removes the groups of
stopped instances once their offsets expire. The same events clear remembered channel access, so while they are late or
missed a removed member may keep it for up to `message.membership-cache.ttl` (1 minute).

Typing (`TypingStarted`) and presence (`PresenceUpdated`) ride on `message.message.v1`. Live sessions are kept in Redis under `message:presence:*`, renewed on every heartbeat; one
Lua script per change decides atomically whether a user came online or went offline, so each change is announced once,
and a sweep on every instance (every 15 s) announces the users of crashed instances offline.
