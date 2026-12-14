# 016: Ink & Volt restyle of the web client

**Service(s)**: frontend
**Status**: In progress

## Goal

Restyle the existing React client to the "Ink & Volt" design: dark ink surfaces with high-saturation accents (electric
lime, hot pink, cyan, orange, violet), so Chatter reads as its own product rather than a Discord clone. Behavior,
routes, copy and API calls stay as they are; only the look changes.

## Where the design is

- Canvas (rendered, clickable, the reference to look at): https://claude.ai/artifact/8jGRyzfs4UZSvAnuezuZt1, page
  **Current pages**. The **Concept** page is an earlier exploration (messages, reactions, voice) for later phases: do not
  build it now.
- Source of each screen: `design/*.dc.html` in this folder (HTML with inline styles; `{{volt}}` is the accent, default
  `#C8FF2E`). They need the canvas runtime, so read them as source; do not open them in a browser.

| Design file | Implements |
|---|---|
| `Login.dc.html` | `pages/LoginPage.tsx`, `features/auth/components/SignInForm.tsx`, `app/layouts/AuthLayout.tsx` |
| `Register.dc.html` | `pages/RegisterPage.tsx`, `RegisterForm.tsx` |
| `VerifyEmail.dc.html` | `pages/VerifyEmailPage.tsx`, `VerifyEmail.tsx` |
| `HomeEmpty.dc.html` | `pages/HomePage.tsx`, `app/layouts/ServerRail.tsx`, `UserPanel.tsx`, `Columns.tsx` |
| `Guild.dc.html` | `pages/GuildPage.tsx`, `GuildMenu.tsx`, `ChannelList.tsx`, `MemberList.tsx`, `GuildRailItems.tsx` |
| `InviteJoin.dc.html` | `pages/InvitePage.tsx` |
| `NotFound.dc.html` | `pages/NotFoundPage.tsx` |
| `AddGuildDialog.dc.html` | `features/guilds/components/AddGuildDialog.tsx` |
| `InviteDialog.dc.html` | `InviteDialog.tsx` |
| `GuildSettingsDialog.dc.html` | `GuildSettingsDialog.tsx` |
| `ChannelDialog.dc.html` | `features/channels/components/ChannelDialog.tsx` |
| `ConfirmDialogs.dc.html` | `shared/ui/confirm-dialog.tsx`, the kick/ban dialogs in `MemberList.tsx` |

## Decisions

- Tokens first: every color, radius and font goes into `frontend/src/index.css` (rule in `frontend/CLAUDE.md`); the
  hex values in the design files map to tokens, never into components.
- Palette: rail `#0B0D12`, sidebar `#12151C`, main `#171B24`, raised `#1D2130`/`#222736`, border `#262B3A`/`#2C3244`;
  text `#ECEEF5`, muted `#9AA1B5`, faint `#8A91A8`; primary lime `#C8FF2E` (dark text on it), danger/badge pink
  `#FF3D8B`, info cyan `#2EE6FF`, warning/idle orange `#FF8A1F`, owner amber `#FFB21E`, violet `#7C4DFF`.
- Dark only: the design has no light theme; make the dark tokens the default and drop or alias the light set.
- Shapes: squircle guild icons and avatars (radius ~ 1/3 of size), inputs and buttons radius 12-14px, dialogs 26px;
  primary buttons have a solid 5-6px drop shadow (`#6B8A12` under lime, `#A3134F` under pink).
- Type: Space Grotesk for headings and guild initials, Inter for text (Google Fonts).
- Restyle the shadcn primitives in `shared/ui/` (button variants, input, dialog, tabs, dropdown) instead of
  styling each feature component.
- Auth pages switch from a centered card to the split layout (lime brand panel + form).

## Out of scope

- Messages, reactions, voice, typing indicator, online status (the Concept page; later phases).
- Any copy, route, validation or API change. Where a design shows different copy, the code's copy wins.
- The "Add a guild" button in the home empty state is a design suggestion: add it only if the user agrees.

## Acceptance

- [x] Every screen and dialog in the table matches its design at 1440×900 (colors, shapes, spacing within a few px).
- [x] No hex or oklch literal outside `index.css`: `grep -rnE "#[0-9a-fA-F]{6}|oklch\(" frontend/src --include=*.tsx` is empty.
- [ ] `npm run lint`, `npm run build` and the existing tests pass in `frontend/`.

## Tasks

- [x] T1 frontend: tokens and fonts in `src/index.css`. Verify: build passes.
- [x] T2 frontend: restyle `shared/ui/` primitives (button incl. primary/danger/ghost, input, textarea, dialog, tabs, dropdown, confirm-dialog). Verify: lint + build.
- [x] T3 frontend: app shell (`ServerRail`, `GuildRailItems`, `rail-item`, `Columns`, `UserPanel`) per `Guild.dc.html` / `HomeEmpty.dc.html`.
- [x] T4 frontend: auth layout and pages per `Login`, `Register`, `VerifyEmail` designs.
- [x] T5 frontend: guild page pieces (`GuildMenu`, `ChannelList`, `MemberList`) and home, invite, not-found pages.
- [x] T6 frontend: dialogs per the five dialog designs.
- [x] T7 frontend: run the app and compare each screen with the canvas.

## Docs to update

- [x] `frontend/CLAUDE.md` if the token names or the theme rule change.
