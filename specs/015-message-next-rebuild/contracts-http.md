# HTTP contract: message-next

All routes need a valid access token; the caller is the token's subject. Ids are strings. Errors use the `ApiError`
body shared with profile (`status`, `code`, `message`, `timestamp`, `errors[]`).

| Method and path | Body | Success | Notable errors |
|---|---|---|---|
| `POST /api/v1/channels/{channelId}/attachments` | `{files:[{fileName, contentType, size}]}` (1–10) | 200 `{tickets:[{attachmentId, uploadUrl, method, headers, fields, expiresAt}]}` | 403 not a member, 422 `attachment_rejected` (too many, too large), 400 invalid name or type |
| *client* `PUT {uploadUrl}` | the file, with exactly `headers` | 200 from R2 | 412 when the key already holds a file |
| `POST /api/v1/attachments/{attachmentId}/complete` | — | 200 `{attachmentId, fileName, contentType, size, width, height}`; repeating it gives the same answer | 404 unknown, 410 `upload_expired`, 409 `upload_incomplete`, 422 empty, too large or unreadable image |
| `GET /api/v1/channels/{channelId}/messages?limit=&before=\|after=\|around=` | — | 200 `[{id, channelId, authorId, content, replyTo, attachments:[{id, fileName, contentType, size, width, height}], createdAt, editedAt}]`, newest first | 403 not a member (also for a channel that does not exist), 400 more than one anchor, `limit` outside 1–100, bad id |
| `POST /api/v1/channels/{channelId}/messages` | `{content, replyTo?, attachmentIds?, nonce}` | 201 `{messageId, repeated:false}`; 200 with `repeated:true` for a nonce already sent | 403, 400 empty message or missing nonce, 409 `attachment_not_usable` (nothing was claimed) |
| `PATCH /api/v1/channels/{channelId}/messages/{messageId}` | `{content?, keptAttachmentIds?}` | 200 `{changed}` | 403 not a member or not the author, 404, 400 kept id not in the message |
| `DELETE /api/v1/channels/{channelId}/messages/{messageId}` | — | 204, also when already gone | 403 not a member, or neither the author nor the guild owner |

Client rules (R3): start uploads when files are picked; complete each file right after its PUT; send the message once
every file is complete, with a nonce; keep one send queue per channel.

## Guild context (built 2026-12-05: research.md R14, R17; icon 2026-12-06: R18)

Who may call: **U** any signed-in user, **M** a member of the guild, **O** its owner.

| Method and path | Who | Body | Success | Notable errors |
|---|---|---|---|---|
| `POST /api/v1/guilds` | U | `{name, description?}` | 201 the guild with its channels (a first channel `general`) | 400 name or description |
| `GET /api/v1/guilds` | U | — | 200 the caller's guilds | |
| `GET /api/v1/guilds/{guildId}` | M | — | 200 `{id, name, description, ownerId, createdAt, channels:[{id, name, topic, createdAt}]}` | 403 |
| `PATCH /api/v1/guilds/{guildId}` | O | `{name?, description?}` | 200 the guild | 403, 400 |
| `DELETE /api/v1/guilds/{guildId}` | O | — | 204; every channel is queued for purge | 403 |
| `POST /api/v1/guilds/{guildId}/icon/upload` | O | `{contentType, size}` (`image/jpeg`, `image/png` or `image/webp`; ≤ 5 MB) | 200 `{imageId, uploadUrl, method, headers, fields, expiresAt}` | 403, 400 no size, 422 `image_rejected` (type or size) |
| *client* `PUT {uploadUrl}` | | the file, with exactly `headers` | 200 from R2 | 412 when the key already holds a file |
| `POST /api/v1/guilds/{guildId}/icon/commit` | O | `{imageId}` | 200 the guild with its new `iconId`; repeating it gives the same answer | 403, 404 unknown ticket, 410 `upload_expired`, 409 `upload_incomplete`, 422 `image_rejected` (not JPEG, PNG or WebP, larger than 1024 px, unreadable) |
| `DELETE /api/v1/guilds/{guildId}/icon` | O | — | 204, also when there was no icon | 403 |
| `PUT /api/v1/guilds/{guildId}/owner` | O | `{userId}` | 204; to the owner itself changes nothing | 403, 422 `not_a_member` |
| `POST /api/v1/guilds/{guildId}/channels` | O | `{name, topic?}` | 201 the channel | 403, 400 |
| `PATCH /api/v1/channels/{channelId}` | O | `{name?, topic?}` | 200 the channel | 403, 400 |
| `DELETE /api/v1/channels/{channelId}` | O | — | 204; queued for purge in the same transaction | 403 |
| `GET /api/v1/guilds/{guildId}/members?after=&limit=` | M | — | 200 `[{userId, joinedAt, owner}]`, by user id; `limit` 1–1000, default 100 | 403, 400 |
| `DELETE /api/v1/guilds/{guildId}/members/@me` | M | — | 204 leave | 403 not a member, 409 `owner_cannot_leave` |
| `DELETE /api/v1/guilds/{guildId}/members/{userId}` | O | — | 204 kick, also when not a member | 403, 409 `owner_protected` |
| `PUT /api/v1/guilds/{guildId}/bans/{userId}` | O | `{reason?}` (≤ 512), body optional | 204; removes the membership too; banning again replaces the reason | 403, 409 `owner_protected`, 400 reason |
| `DELETE /api/v1/guilds/{guildId}/bans/{userId}` | O | — | 204, also when not banned | 403 |
| `GET /api/v1/guilds/{guildId}/bans` | O | — | 200 `[{userId, reason, bannedBy, bannedAt}]` | 403 |
| `POST /api/v1/guilds/{guildId}/invites` | O | `{maxUses?, expiresInSeconds?}` (1–1000; 60 s – 30 days), body optional | 201 `{code, guildId, inviterId, maxUses, uses, expiresAt, createdAt}` | 403, 400 |
| `GET /api/v1/guilds/{guildId}/invites` | O | — | 200 the invites, newest first, expired and used-up ones included | 403 |
| `DELETE /api/v1/invites/{code}` | O of its guild | — | 204 | 403, 404 |
| `POST /api/v1/invites/{code}/join` | U | — | 200 the guild with its channels, also when already a member (no use counted) | 404 unknown code, 410 `invite_unusable` (expired or used up), 403 banned, 400 malformed code |

The gateway already routes `/api/v*/guilds/**` and `/api/v*/invites/**` to the service.

A guild in a response is `{id, ownerId, name, description, iconId, createdAt, channels:[{id, guildId, name, topic,
createdAt}]}`, channels oldest first; `GET /api/v1/guilds` returns a list of them. A guild or channel that does not
exist answers 403 like one the caller may not see. `PATCH` leaves absent fields as they are; an empty `description` or
`topic` clears it. The guild owner may also `DELETE` another member's message (R14); editing stays the author's.

History (R15): without an anchor the page holds the newest messages; `limit` defaults to 50. Scroll back with
`before` = the oldest id shown. After a reconnect, call `after` = the newest id seen and repeat with the newest id of
each page until a page comes back shorter than `limit`. `around` centres the page on a message, for jumping to a reply;
it still works when that message was deleted. An attachment is served at
`{R2 public URL}/messages/{channelId}/{attachment id}` and a guild icon at
`{R2 public URL}/guilds/{guildId}/icon/{iconId}`; the client builds the URL.
