import type { InfiniteData, QueryClient } from "@tanstack/react-query";
import type { components } from "@/shared/api/schema/message";
import { useHistoryState } from "./store";

export type Attachment = components["schemas"]["AttachmentResponse"];

export type Reaction = components["schemas"]["ReactionResponse"];

/** One user's reaction to a message, as `MESSAGE_REACTION_ADD` and `_REMOVE` carry it. */
export type ReactionChange = { channelId: string; messageId: string; userId: string; emoji: string };

/** A message as history returns it, plus the client-side state of one being sent. */
export type Message = components["schemas"]["MessageResponse"] & {
  /** The client nonce of a send started here; matches `MESSAGE_CREATE.nonce`. */
  nonce?: string;
  state?: "sending" | "failed";
};

/** Where a history page is read from: no anchor for the newest page, else one of `before`, `after` or `around` an id. */
export type Anchor = { before?: string; after?: string; around?: string };

/** History pages, newest first: `fetchNextPage` adds older ones at the end, `fetchPreviousPage` newer ones in front. */
export type MessagePages = InfiniteData<Message[], Anchor | undefined>;

/** One page of who reacted; `next` is kept apart from the ids, so removing someone does not look like the last page. */
export type ReactionUserPages = InfiniteData<{ userIds: string[]; next: string | undefined }, string | undefined>;

/** Query keys of this feature; realtime patches the same keys. */
export const messageKeys = {
  all: ["messages"] as const,
  channel: (channelId: string) => ["messages", channelId] as const,
  one: (channelId: string, messageId: string) => ["messages", channelId, "one", messageId] as const,
  reactionUsers: (channelId: string, messageId: string, emoji: string) =>
    ["messages", channelId, "reactions", messageId, emoji] as const,
  /** The paged list; under `reactionUsers`, so what refreshes that refreshes this too. */
  reactionUserPages: (channelId: string, messageId: string, emoji: string) =>
    ["messages", channelId, "reactions", messageId, emoji, "pages"] as const,
};

/**
 * The anchors, by channel, whose page was read up to the newest message. Kept by value: the query cache copies page
 * params, so an anchor object does not keep its identity.
 */
const present = new Map<string, Set<string>>();

const anchorKey = (anchor: Anchor) => `${anchor.after ?? ""}/${anchor.around ?? ""}/${anchor.before ?? ""}`;

/** Records whether the page read at `anchor` reached the newest message (nothing newer to load). */
export function setReachesPresent(channelId: string, anchor: Anchor, reaches: boolean) {
  const keys = present.get(channelId) ?? new Set<string>();
  present.set(channelId, keys);
  if (reaches) keys.add(anchorKey(anchor));
  else keys.delete(anchorKey(anchor));
}

/** True when the loaded history ends at the newest message, so live messages can be added to it. */
export function isAtPresent(channelId: string, data: Pick<MessagePages, "pageParams"> | undefined): boolean {
  const first = data?.pageParams[0];
  return !first || !!present.get(channelId)?.has(anchorKey(first));
}

/** Newest first, by Snowflake id (ids are strings; pending sends have no id yet and sort as newest). */
function newerFirst(a: Message, b: Message): number {
  if (!a.id) return -1;
  if (!b.id) return 1;
  const x = BigInt(a.id);
  const y = BigInt(b.id);
  return x === y ? 0 : x > y ? -1 : 1;
}

function update(queryClient: QueryClient, channelId: string, change: (pages: Message[][]) => Message[][]) {
  queryClient.setQueryData<MessagePages>(messageKeys.channel(channelId), (data) =>
    data ? { ...data, pages: change(data.pages) } : data,
  );
}

/**
 * Inserts or replaces a message: matched by id, else by the nonce of a pending send (the server's copy replaces it).
 * New messages go into the newest page; while older history is shown they are not added (a gap would open), and the
 * channel is marked as having missed some. Does nothing when the channel's history is not loaded.
 */
export function upsertMessage(queryClient: QueryClient, message: Message) {
  const channelId = message.channelId;
  if (!channelId) return;
  const atPresent = isAtPresent(channelId, queryClient.getQueryData<MessagePages>(messageKeys.channel(channelId)));
  update(queryClient, channelId, (pages) => {
    const matches = (m: Message) =>
      (!!message.id && m.id === message.id) || (!!message.nonce && !m.id && m.nonce === message.nonce);
    if (pages.some((page) => page.some(matches))) {
      let replaced = false;
      return pages.map((page) =>
        page.flatMap((m) => {
          if (!matches(m)) return [m];
          if (replaced) return []; // the pending copy and the server copy were both present
          replaced = true;
          return [{ ...m, ...message, state: message.state }];
        }),
      );
    }
    if (!atPresent) {
      useHistoryState.getState().setMissed(channelId, true);
      return pages;
    }
    const [first = [], ...rest] = pages;
    return [[message, ...first].sort(newerFirst), ...rest];
  });
}

export function patchMessage(
  queryClient: QueryClient,
  channelId: string,
  match: (m: Message) => boolean,
  patch: Partial<Message>,
) {
  update(queryClient, channelId, (pages) => pages.map((page) => page.map((m) => (match(m) ? { ...m, ...patch } : m))));
}

/**
 * Adds or removes one user's reaction. The server only tells about real changes, so another user's moves the count by
 * one; the viewer's own counts only when it changes `me`, because a click here shows before its event arrives.
 */
export function applyReaction(
  queryClient: QueryClient,
  { channelId, messageId, userId, emoji }: ReactionChange,
  added: boolean,
  viewerId: string | null,
) {
  const own = userId === viewerId;
  const change = (reactions: Reaction[]): Reaction[] => {
    const current = reactions.find((r) => r.emoji === emoji);
    if (!current) return added ? [...reactions, { emoji, count: 1, me: own }] : reactions;
    if (own && !!current.me === added) return reactions;
    const count = (current.count ?? 0) + (added ? 1 : -1);
    if (count <= 0) return reactions.filter((r) => r !== current);
    return reactions.map((r) => (r === current ? { ...r, count, me: own ? added : r.me } : r));
  };
  update(queryClient, channelId, (pages) =>
    pages.map((page) =>
      page.some((m) => m.id === messageId)
        ? page.map((m) => (m.id === messageId ? { ...m, reactions: change(m.reactions ?? []) } : m))
        : page,
    ),
  );
}

export function removeMessage(queryClient: QueryClient, channelId: string, match: (m: Message) => boolean) {
  update(queryClient, channelId, (pages) => pages.map((page) => page.filter((m) => !match(m))));
}

/** A loaded message, e.g. the one a reply points at. */
export function findMessage(data: MessagePages | undefined, messageId: string): Message | undefined {
  for (const page of data?.pages ?? []) {
    const found = page.find((m) => m.id === messageId);
    if (found) return found;
  }
  return undefined;
}
