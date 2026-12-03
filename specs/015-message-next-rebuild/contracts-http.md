# HTTP contract: message-next

All routes need a valid access token; the caller is the token's subject. Ids are strings. Errors use the `ApiError`
body shared with profile (`status`, `code`, `message`, `timestamp`, `errors[]`).

| Method and path | Body | Success | Notable errors |
|---|---|---|---|
| `POST /api/v1/channels/{channelId}/attachments` | `{files:[{fileName, contentType, size}]}` (1–10) | 200 `{tickets:[{attachmentId, uploadUrl, method, headers, fields, expiresAt}]}` | 403 not a member, 422 `attachment_rejected` (too many, too large), 400 invalid name or type |
| *client* `PUT {uploadUrl}` | the file, with exactly `headers` | 200 from R2 | 412 when the key already holds a file |
| `POST /api/v1/attachments/{attachmentId}/complete` | — | 200 `{attachmentId, fileName, contentType, size, width, height}`; repeating it gives the same answer | 404 unknown, 410 `upload_expired`, 409 `upload_incomplete`, 422 empty, too large or unreadable image |
| `POST /api/v1/channels/{channelId}/messages` | `{content, replyTo?, attachmentIds?, nonce}` | 201 `{messageId, repeated:false}`; 200 with `repeated:true` for a nonce already sent | 403, 400 empty message or missing nonce, 409 `attachment_not_usable` (nothing was claimed) |
| `PATCH /api/v1/channels/{channelId}/messages/{messageId}` | `{content?, keptAttachmentIds?}` | 200 `{changed}` | 403 not a member or not the author, 404, 400 kept id not in the message |
| `DELETE /api/v1/channels/{channelId}/messages/{messageId}` | — | 204, also when already gone | 403 |

Client rules (R3): start uploads when files are picked; complete each file right after its PUT; send the message once
every file is complete, with a nonce; keep one send queue per channel.
