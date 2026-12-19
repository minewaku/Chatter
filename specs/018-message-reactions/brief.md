# 018: Message reactions

**Service(s)**: message (backend only; the frontend chips and picker are a follow-up)
**Status**: In progress

## Goal

Members can react to a message with a Unicode emoji, see how many people reacted with each one and whether they did,
and see reactions change live. Reactions were one of the concept design parts left out of 017 because the backend had
no support for them.

## Decisions

- **Separate Scylla table, not a column on `message`**: attachments live in the message row because the author writes
  them once. Many users write reactions at any time after that. A frozen collection would lose concurrent writes. A
  non-frozen set would put every reaction cell and its removal tombstones into the history read path, and an `UPDATE`
  on a deleted message would create a ghost row.
- **Same partition key as messages**: `PRIMARY KEY ((channel_id, bucket), message_id, emoji, user_id)`, with `bucket`
  from `MessageBuckets.of(messageId)`. One history page reads its reactions with one `message_id` range query per
  bucket it touched, not one query per message.
- **One row per user, emoji and message; no counter columns**: insert and delete are idempotent, so retries and double
  clicks are harmless. Scylla counters are not idempotent and drift on retry. Counts are computed from the rows.
- **Adding and removing are idempotent and answer 204 either way**: adding twice or removing a reaction that isn't
  there is not an error, which is what a toggling client needs.
- **Unicode emoji only**: the path value must be a single grapheme cluster made of emoji code points (checked with
  `Character.isEmoji` and friends, Java 21). Custom guild emoji would need image uploads.
- **At most 20 distinct emoji per message**: adding an emoji the message doesn't have yet past that limit is refused
  (400). Adding to an existing emoji always works. The check reads before it writes; two racing first reactions may
  end at 21, which is acceptable.
- **The guild owner may remove anyone's reaction**: the same rule as deleting someone else's message, for moderation.
- **Reactions are not checked against the message on read**: when a message is deleted its reactions are deleted
  too, but rows left behind by a race (reacting while the message is deleted) are never shown, because reactions are
  only read for messages a page returned.
- **Realtime is best effort, like message events**: `MESSAGE_REACTION_ADD` and `MESSAGE_REACTION_REMOVE` ride on
  `message.message.v1`. A client that reconnects reloads the visible page of its open channel to pick up reactions it
  missed on older messages (`after=` only brings newer messages).
- **Leaving or being removed from a guild keeps that user's reactions**: the same as their messages.

## Out of scope

- Frontend: reaction chips, emoji picker, "who reacted" tooltip (next step, Ink & Volt style)
- Custom guild emoji, super or animated reactions, "remove all reactions" for an emoji or a message
- Notifying the author that someone reacted

## HTTP

Paths are under `/api/v1/channels/{channelId}/messages/{messageId}/reactions`; `{emoji}` is URL-encoded.

| Method and path | Who | Success | Errors |
|---|---|---|---|
| `PUT …/reactions/{emoji}/@me` | member | 204 | 400 not an emoji or limit of 20 reached, 403, 404 message |
| `DELETE …/reactions/{emoji}/@me` | member | 204 | 400, 403, 404 message |
| `DELETE …/reactions/{emoji}/{userId}` | guild owner | 204 | 400, 403, 404 message |
| `GET …/reactions/{emoji}?after=<userId>&limit=<1-100, default 25>` | member | 200 `[{userId}]` by user id | 400, 403, 404 message |

The membership check comes first (403), as in `DeleteMessageService`, so a stranger learns nothing about message ids.

Every message in history gains `reactions: [{emoji, count, me}]`, ordered by each emoji's first reaction time. It is an
empty list when nobody has reacted, and on `MESSAGE_CREATE`. `MESSAGE_UPDATE` leaves the field out: an edit does not
change reactions, and `me` differs per reader while every member receives the same frame. Clients keep what they have.

## Realtime

| `t` | `d` |
|---|---|
| `MESSAGE_REACTION_ADD` | `{guildId, channelId, messageId, userId, emoji}` |
| `MESSAGE_REACTION_REMOVE` | `{guildId, channelId, messageId, userId, emoji}` |

A dispatch is sent only when the write changed something: adding an existing reaction or removing a missing one sends
nothing.

## Acceptance

- [x] A member PUTs 👍 on a message: 204; history shows `{emoji:"👍", count:1, me:true}` for them and `me:false` for
      another member; the guild receives `MESSAGE_REACTION_ADD`.
- [x] The same PUT again: 204, the count stays 1, no second dispatch.
- [x] DELETE `@me`: 204, the emoji disappears from `reactions`, the guild receives `MESSAGE_REACTION_REMOVE`; a second
      DELETE is 204 with no dispatch.
- [x] A 21st distinct emoji is 400; another user adding one of the existing 20 is 204.
- [x] `PUT …/reactions/abc/@me` and a two-emoji value are 400.
- [x] A non-member gets 403 on every route, even for a message id that does not exist; a member gets 404 for a missing
      message.
- [x] The owner removes another user's reaction: 204; a non-owner doing it gets 403.
- [x] `GET …/reactions/👍` lists user ids in order and pages with `after`.
- [x] Deleting a message deletes its reactions; purging a deleted channel deletes its reactions.
- [x] A history page spanning two buckets reads reactions with at most one query per bucket.

## Tasks

- [x] T1 message-core: model `Emoji` (validation), `Reaction`, `ReactionSummary {emoji, count, me}`; port `ReactionLog`
      (`add` and `remove` return whether anything changed, `summaries(channelId, messageIds, viewer)`, `users(...)`,
      `count distinct`, `deleteFor(message)`, `deleteAllIn(channel, since, until)`). Verify: model unit tests.
- [x] T2 message-core: use cases `AddReaction`, `RemoveReaction` (self or owner), `ListReactionUsers`; publish through
      `MessageEventPublisher.reactionAdded/reactionRemoved`. Verify: service tests next to `DeleteMessageServiceTest`.
- [x] T3 message-core: `ReadHistoryService` attaches summaries; `DeleteMessageService` and
      `PurgeDeletedChannelsService` delete reactions (before the message, so a failure can be retried).
      Verify: `ReadHistoryServiceTest`, `DeleteMessageServiceTest`, `PurgeDeletedChannelsServiceTest`.
- [x] T4 message-infrastructure: `ScyllaReactionLog` under `adapter/outbound/message/.../scylla`, creating its table
      at start-up like `ScyllaMessageLog`; Kafka publisher adds the two event types. Verify: a Scylla test like
      `ScyllaMessageLogHistoryTest` (multi-bucket page, idempotent add and remove), the ArchUnit tests.
- [x] T5 message-presentation: `ReactionController`, `reactions` on `MessageResponse` and on the realtime message
      payloads, the two dispatches in `RealtimeDispatcher`, error mapping. Verify: `RealtimeDispatcherTest`, controller
      tests, `./mvnw test` in `services/message`.
- [x] T6 Manual check against the running stack through the gateway: the acceptance list, with two users on sockets.

## Docs to update

- [x] `services/message/README.md`: HTTP table (the four routes and the `reactions` field), Realtime table (two
      events), client duties (reload the visible page after reconnecting)
- [x] OpenAPI annotations on `ReactionController`
