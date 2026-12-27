# Frontend roadmap

Decisions (2026-12-08): React/Vite/TS SPA, desktop first, AI-led visual design within shadcn/ui + Tailwind
constraints, owner reviews screenshots at the end of each phase. Each phase is a vertical slice verified in a browser.

## Phase 0 — API contract for agents

- [x] Add springdoc to `profile` and `message` (identity-access already has it), summaries on every endpoint
- [x] Ids in responses are strings everywhere (`RegisterResponse.userId`, `ProfileResponse.userId` fixed)
- [x] `scripts/api-sync.mjs`: fetch docs → `api/*.json`, `openapi-typescript` → `src/shared/api/schema/*.ts`,
      `docs/api-index.md`
- [x] `docs/api.md`: auth flow, error model, uploads, WebSocket protocol and events
- [x] Run api-sync against the running stack and commit `api/*.json` (needed `readAll(ApiError)` in all three
      services' OpenAPI config: `FieldError` was referenced but not defined)

## Phase 1 — Scaffold

- [x] Vite + React + TS (5.9: openapi-typescript needs ^5), Tailwind 4, shadcn/ui, ESLint, Prettier, Playwright
- [x] Theme tokens (`src/index.css`), app shell (rail · sidebar · main · members), placeholder routes
- [x] Vite proxy `/api` (incl. WebSocket) → gateway; `api:sync` script and `openapi-typescript` dev dependency
- [x] Playwright smoke test green
- [ ] Owner reviews the screenshots in `e2e/screenshots/`

## Phase 2 — Auth end to end

- [x] Register, email verification, sign in, sign out
- [x] Decided (2026-12-09): email links keep pointing at the gateway (JSON answer); `/verify-email` shows "check your
      inbox" + resend, and also confirms a `?token=` if the link is ever switched to it
- [x] In-memory access token, single-flight refresh on 401, route guards
- [x] Playwright: register → verify → sign in → reload keeps session (`e2e/auth.spec.ts`; needs identity-access
      mailing to Mailpit, see `e2e/support/auth.ts`)

- [x] Password reset: "Forgot password?" → mailed link → new password (`specs/019-password-reset`,
      `e2e/password-reset.spec.ts`)

## Phase 3 — Guilds and channels

- [x] Guild list in the rail, create or join (dialog, or `/invite/:code` links), guild menu (invite, settings, leave)
- [x] Settings: name, description, icon upload/remove, bans (lift), ownership transfer, delete
- [x] Decided (2026-12-09): `GuildResponse` keeps only `iconId` (like Discord); the client builds
      `{VITE_STORAGE_PUBLIC_URL}/guilds/{guildId}/icon/{iconId}` and shows initials without it
- [x] Members column (names from profile), owner can kick, ban (with reason), transfer ownership
- [x] Channel list, create, edit (name, topic), delete; `/channels/:guildId` opens the first channel
- [x] Playwright `e2e/guilds.spec.ts` green against the running stack (owner flow; invite → join → ban → rejoin refused)
- [x] Fixed: rail items lost their styles (`TooltipTrigger asChild` stringified NavLink's function className); rail
      items are now `shared/ui/rail-item.tsx` with an explicit `active`
- [ ] Owner reviews `guild*.png` screenshots

## Phase 4 — Messages and realtime

Built in the look of the canvas's Concept boards, limited to what the backend serves (`specs/017-concept-pages`).

- [x] History with infinite scroll, send with client nonce, edit, delete, reply
- [x] Attachments via presigned upload (max 10)
- [x] WebSocket: connect/auth, reconnect, message/guild/channel/member events, typing, presence
- [x] Home page per the Concept board: create / join cards, guild cards with role, members and online count
- [x] Playwright `e2e/messages.spec.ts` green against the running stack (2026-12-16, full suite 26/26)
- [x] Reactions: chips with live counts, emoji picker (search, categories, keyboard), who reacted on hover
      (backend: `specs/018-message-reactions`)
- [x] Reactions dialog: everyone who reacted, per emoji; the guild owner removes a reaction
      (`specs/020-missing-ui`, `e2e/reactions-dialog.spec.ts`)
- [x] A reply jumps to its original even when it is pages back (history then pages both ways), "Jump to present"
      returns (`specs/020-missing-ui`, `e2e/jump-to-message.spec.ts`)
- [ ] Owner reviews `messages.png`, `home.png`, `reactions.png` and `emoji-picker.png`

## Phase 5 — Profile and settings

- [x] Profile, avatar and banner upload
- [x] Profile popover from a message author or a member row, with the owner's member actions
      (`specs/020-missing-ui`, `e2e/profile-popover.spec.ts`)
- [x] Account: email, username, password change, sessions list and revocation, account closure (Settings dialog,
      Account tab; email and "this device" come from the token's `email` and `sid` claims)
- [x] Playwright `e2e/account.spec.ts` green against the running stack (2026-12-16)

## Phase 6 — Phone layout

Every board of the canvas's Phone page, below 768 px (`specs/021-phone-layout`).

- [x] Auth pages, home, guild with its drawers, messages with long-press actions, profile sheets, guild dialogs,
      settings, toasts; `e2e/phone.spec.ts` (mocked API) green (2026-12-23)
- [ ] Desktop e2e suite run again against the running stack
- [ ] Try it on a real phone: the keyboard over the composer and sheets on iOS, long press, swipes
