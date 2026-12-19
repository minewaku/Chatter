# 017: Concept pages on the existing backend (messages, realtime, home)

**Service(s)**: frontend
**Status**: In progress

## Goal

Bring the canvas's **Concept** boards (`specs/016-ink-volt-restyle/design/Main.dc.html`, `Home.dc.html`) into the
client, limited to what the backend serves today. This is roadmap Phase 4 (messages and realtime) in the Ink & Volt
look, plus the new home page. Where the design shows a feature the backend lacks, the client leaves it out instead of
faking it.

## What the design shows vs. what is built

| Design element (Main / Home) | Backend | Built |
|---|---|---|
| Message history, send, edit, delete, reply | yes | yes; infinite scroll, client nonce, owner may delete any message |
| Attachments (composer `+`) | yes (10 files, 25 MB each) | yes; images inline, other files as cards |
| Typing indicator, members online/offline | yes (`TYPING_START`, presences, `PRESENCE_UPDATE`) | yes |
| Live guild, channel, member updates | yes (WebSocket events) | yes |
| Day divider, OWNER badge, name colors, code blocks | client only | yes |
| Members column toggle | client only | yes |
| "Bring your crew in" invite card | invites (owner only) | yes, owner only, dismissible per guild |
| Home: greeting, create card, invite-code card, guild cards with role, member count, online count | yes | yes |
| Voice channels, voice members, mute button, "5 in voice" | no | no |
| Reactions with an emoji picker | yes, since 018 | yes, added after this brief |
| Pins, search, @mentions | no | no |
| Unread and mention badges ("2 new", "3 mentions"), idle status, custom status lines | no | no |
| Invite page with guild preview before joining (`Invite.dc.html`) | no preview endpoint | no; `/invite/:code` keeps joining directly |

## Decisions

- Feature `realtime` owns the socket, presence, typing and connection status, and imports no other feature. `messages`
  and `guilds` subscribe to its dispatch with their own hooks, so there is no import cycle.
- After a reconnect the client resets the message caches and refetches guilds and presences, instead of the `after=`
  catch-up: simpler, and it also picks up edits and deletes missed while offline.
- Attachment URL is built like the guild icon one: `{VITE_STORAGE_PUBLIC_URL}/messages/{channelId}/{attachmentId}`
  (the message service keeps attachments in the shared bucket under `messages/`).
- Home has no sidebar (as in the design); the user panel sits in the page's top-right corner.

## Acceptance

- [ ] Two signed-in users in one guild see each other's messages, edits, deletes and typing without reloading.
- [ ] Older history loads on scroll up; the view stays at the bottom when new messages arrive.
- [ ] The member list groups owner / online / offline and follows `PRESENCE_UPDATE`.
- [x] `npm run typecheck`, `npm run lint`, `npm run build` pass.
- [ ] `e2e/messages.spec.ts` and the existing e2e tests pass against the running stack.

## Tasks

- [x] T1 tokens: name tints, message colors, mono font.
- [x] T2 `features/realtime`: socket (HELLO/IDENTIFY/heartbeat/backoff/4002 refresh), presence, typing.
- [x] T3 `features/messages`: history, send (nonce, optimistic), edit, delete, reply, attachments, components.
- [x] T4 `features/guilds`: event handlers, member list by presence, invite card, guild card; home page.
- [x] T5 pages: `GuildPage` (messages, member toggle), `HomePage`; e2e test for sending a message.

## Docs to update

- [x] `frontend/docs/roadmap.md` Phase 4 checkboxes, `frontend/CLAUDE.md` for the new features and tokens.
