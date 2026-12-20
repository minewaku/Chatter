# 020: UI for what the backend already serves

**Service(s)**: frontend
**Status**: In progress (design done, profile popover and reactions dialog built)

## Goal

Three things the backend supports have no usable UI yet: viewing another user's profile, jumping to the original of a
reply when it is not loaded, and the owner removing someone else's reaction. Design them on the canvas first, then
build them. No backend change is needed.

## For the design session

- Draw in the existing canvas "Chatter app pages", https://claude.ai/artifact/8jGRyzfs4UZSvAnuezuZt1, as new rows on
  its **Current pages** page. Do not create another canvas.
- Follow Ink & Volt: palette, shapes and type are in `specs/016-ink-volt-restyle/brief.md`, the live tokens in
  `frontend/src/index.css`. Dark only, desktop only, 1440×900 boards, UI copy in English.
- What the screens look like today: `frontend/e2e/screenshots/` (`messages.png`, `reactions.png`, `guild-members.png`,
  `account.png`). Where these and older boards differ, the app wins.
- Show only the data listed below. The backend has no roles, direct messages, friends, custom status, idle status,
  mutual guilds, pins, search, mentions or unread counts, so draw no buttons or fields for them.

## 1. Profile popover (do this first)

Today others see only a user's name and avatar. Bio and banner can be set in the settings but nobody else sees them.

**Opens from**: the avatar or name of a message's author, and a row in the member list. It sits beside what was
clicked: to the right of a message, to the left of the member list.

**Data**

| Field | Notes |
|---|---|
| Banner | 5:2 image; optional, else the user's tint color |
| Avatar | optional, else initials on the user's tint |
| Display name | up to 32 characters |
| Bio | single line of text, up to 190 characters, wraps; optional |
| Online / offline | dot on the avatar, as in the member list |
| OWNER badge | when the user owns this guild |
| Member since | date joined this guild; absent when the author has left it |

**Actions**

- Own profile: "Edit profile", which opens the existing settings.
- Guild owner viewing another member: Transfer ownership, Kick, Ban. These open the existing confirm dialogs. Nobody
  else sees them.
- Everyone else: no actions.

**Boards**

- [ ] Full profile, opened from a message, in the context of the guild page
- [ ] The same, opened from the member list
- [ ] No banner, avatar or bio
- [ ] Longest name and bio
- [ ] Own profile
- [ ] Guild owner's view, with the member actions
- [ ] Author who has left the guild: no "member since", no actions
- [ ] Loading, and "could not load"

The "how others see it" preview in the profile settings (`ProfileSettings.tsx`, `Preview`) should end up looking the
same as this card.

## 2. Jump to the original message

Today clicking "replying to @name" scrolls only when the original is already loaded; otherwise nothing happens.

**Wanted**: the list shows the messages around the original, with the original highlighted for a moment. The user is
then in older history and needs a way back to the newest messages. Both older and newer messages load on scroll.

**Boards**

- [ ] Original just reached, highlighted among its neighbors
- [ ] Viewing older history: a "Jump to present" bar or button above the composer. It must not cover the typing line,
      which also floats above the composer
- [ ] The same when new messages arrived meanwhile (say that there are new ones; no count needed)
- [ ] Loading while the original is fetched
- [ ] Original deleted: the reference already reads "Original message was deleted"; show it as not clickable

## 3. Owner removes someone's reaction

The guild owner may remove one user's reaction, as they may delete anyone's message. Hovering a reaction today shows a
tooltip with at most 10 names and "and N more"; there is no full list.

**Wanted**: a "Reactions" dialog for one message. Any member can open it to see who reacted; only the owner gets a
remove button on each row. How it opens is for the design to settle; suggested: an item in the message's hover
toolbar, since a click on a chip already toggles one's own reaction.

**Content**: one tab per emoji with its count (up to 20 different emoji), then rows of avatar and name; 25 rows load at
a time, more on scroll.

**Boards**

- [ ] Opened by a member: no remove buttons
- [ ] Opened by the owner: remove button on row hover; no confirm step
- [ ] Many emoji (tabs overflow) and a long list that is loading more
- [ ] Removing failed: "Could not remove the reaction. Try again."
- [ ] How it opens: the message's hover state with the new entry point

## Out of scope

- Any backend change.
- Paging the member list past 1000 members.

## For the build session

| Part | API | Code to start from |
|---|---|---|
| 1 | `GET /api/v1/profiles?ids=` through `useProfile` (already cached, includes bio and banner); `joinedAt` from `useMembers` | `features/messages/components/MessageItem.tsx`, `features/guilds/components/MemberList.tsx` |
| 2 | `GET /api/v1/channels/{channelId}/messages` with `around`, then `before` / `after` | `ReplyReference` in `MessageItem.tsx`, `useMessages` in `features/messages/api.ts` (loads older pages only today), `MessageList.tsx` |
| 3 | `GET …/reactions/{emoji}?after=&limit=`, `DELETE …/reactions/{emoji}/{userId}` (owner only) | `features/messages/components/Reactions.tsx` |

Part 2 is the hard one: the cached history must page both ways, and live messages must not be appended while the newest
page is not loaded.

## Acceptance

- [x] User A sets a bio and banner; user B sees both by clicking A's name in a message and in the member list.
- [ ] Clicking a reply whose original is several pages back shows the original; "Jump to present" returns to the newest.
- [x] The owner removes another user's reaction and everyone sees it go; a member sees no remove button.
- [ ] `npm run typecheck`, `npm run lint` and `npm run build` pass.

## Tasks

- [x] T1 design: the boards above on the canvas; the owner of the project reviews them.
- [x] T2 frontend: profile popover.
- [x] T3 frontend: reactions dialog.
- [ ] T4 frontend: jump to the original and back.
