# 021: Phone layout

**Service(s)**: frontend
**Status**: Built 2026-12-23

## Goal

Make the app work on phones as drawn on the **Phone** page of the canvas "Chatter app pages"
(https://claude.ai/artifact/8jGRyzfs4UZSvAnuezuZt1#page-1a053afe437a). The boards are copied to `design/`
(`Phone*.dc.html`, 390x844, inline styles). The desktop look must not change.

## Rules from the canvas

- One layout from 390 up to 767 px, the desktop one from 768 (Tailwind `md:`). Copy in the code wins over the boards'.
- Auth: the brand panel moves on top of the form. Pages with a long form keep only the logo strip. Inputs use 16 px
  text, or iOS zooms in on focus.
- Link results: the panel color is the outcome, as on desktop.
- The channel fills the screen. Guilds and channels slide in from the left (menu button or swipe right), members from
  the right. Tapping the dimmed part closes them; picking a channel closes the drawer. Home puts your guilds first,
  then create and join. The owner's edit pencils are always shown on touch.
- A long press on a message opens its actions, in place of the hover toolbar. Enter adds a new line on a phone; only
  the button sends. Editing gets Cancel and Save buttons. The five quick emoji use the existing reactions API.
- The profile popover becomes a bottom sheet: same card, full width, 5:2 banner.
- Short dialogs become bottom sheets: drag down, tap outside or X to close. Dialogs with tabs become full screens with
  a back button and, where there is a form, a save bar at the bottom. Confirmations stack their buttons, action on top.
- Toasts move to the top, under the header; full width less 10 px each side; same timing, 2 at most.

## Screens

Tick a screen when it is built and its screenshot (`frontend/e2e/phone.spec.ts`, mocked API) was compared to its board.

- [x] Auth: Login, Register, VerifyEmail, Forgot, Reset
- [x] Link results: Verify Checking/Ok/Already/Invalid, Change Ok/Already/Invalid
- [x] Home, HomeEmpty
- [x] Nav, NavOwner, Members (drawers)
- [x] Guild channel: message rows, composer, typing line (its header is done)
- [x] Joining, JoinFailed, NotFound
- [x] MessageActions, MessageOwn, Emoji, Reply, Edit, Jump, Reactions, Delete
- [x] Profile, ProfileOwnerView, ProfileOwn
- [x] GuildMenuOwner, GuildMenuMember, AddGuild, Invite, ChannelCreate, ChannelEdit
- [x] GuildOverview, GuildBans, GuildOwnership, Leave, Ban
- [x] SettingsProfile, SettingsAccount, Toasts, ToastFailed
- [x] `frontend/CLAUDE.md` and `docs/roadmap.md` describe the phone layout

## Working in a loop of sessions

After each screen, run `python3 specs/021-phone-layout/context-used.py`. At around 40%, tick what is done, note
anything unfinished below, and start the next session from the worktree root, then stop:

    claude --bg --name chatter-phone-N "Implement the phone layout: continue specs/021-phone-layout/brief.md at the \
    first unticked screen. After each screen, if the current session context is round 40%, start a new session then \
    continue. Keep this rule and put it in the prompt of the next session, so the loop goes on until all screens are done."

## Notes for the next session

All screens are built. Differences from the boards on purpose: the code's copy and icons; the settings preview keeps the
5:2 banner, so it shows what others see; a failed profile save stays an error in the form, so the error toast was compared
with a failed invite revocation.
