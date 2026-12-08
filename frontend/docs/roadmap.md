# Frontend roadmap

Decisions (2026-12-08): React/Vite/TS SPA, desktop only, AI-led visual design within shadcn/ui + Tailwind
constraints, owner reviews screenshots at the end of each phase. Each phase is a vertical slice verified in a browser.

## Phase 0 — API contract for agents

- [x] Add springdoc to `profile` and `message` (identity-access already has it), summaries on every endpoint
- [x] Ids in responses are strings everywhere (`RegisterResponse.userId`, `ProfileResponse.userId` fixed)
- [x] `scripts/api-sync.mjs`: fetch docs → `api/*.json`, `openapi-typescript` → `src/shared/api/schema/*.ts`,
      `docs/api-index.md`
- [x] `docs/api.md`: auth flow, error model, uploads, WebSocket protocol and events
- [ ] Run api-sync against the running stack and commit `api/*.json` (needs Phase 1's package.json)

## Phase 1 — Scaffold

- [x] Vite + React + TS (5.9: openapi-typescript needs ^5), Tailwind 4, shadcn/ui, ESLint, Prettier, Playwright
- [x] Theme tokens (`src/index.css`), app shell (rail · sidebar · main · members), placeholder routes
- [x] Vite proxy `/api` (incl. WebSocket) → gateway; `api:sync` script and `openapi-typescript` dev dependency
- [ ] Playwright smoke test green (needs `sudo npx playwright install-deps chromium` once on WSL)
- [ ] Owner reviews the screenshots in `e2e/screenshots/`

## Phase 2 — Auth end to end

- [ ] Register, email verification, sign in, sign out
- [ ] Decide: email links open a frontend route instead of the gateway JSON (identity-access link base URL)
- [ ] In-memory access token, single-flight refresh on 401, route guards
- [ ] Playwright: register → verify → sign in → reload keeps session

## Phase 3 — Guilds and channels

- [ ] Guild list, create, icon, invites (create/accept), members, kick, ban, ownership transfer
- [ ] Channel list and CRUD

## Phase 4 — Messages and realtime

- [ ] History with infinite scroll, send with client nonce, edit, delete, reply
- [ ] Attachments via presigned upload (max 10)
- [ ] WebSocket: connect/auth, reconnect, message/guild/channel/member events, typing, presence

## Phase 5 — Profile and settings

- [ ] Profile, avatar and banner upload
- [ ] Account: email, username, password change, sessions list and revocation, account closure
