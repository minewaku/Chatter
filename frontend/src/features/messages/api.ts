import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { messageApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";
import { useSession } from "@/shared/api/session";
import { uploadToTicket } from "@/shared/api/upload";
import type { components } from "@/shared/api/schema/message";
import {
  type Anchor,
  applyReaction,
  type Attachment,
  findMessage,
  isAtPresent,
  type Message,
  messageKeys,
  type MessagePages,
  patchMessage,
  setReachesPresent,
  type ReactionUserPages,
  removeMessage,
  upsertMessage,
} from "./cache";
import { messageElementId } from "./lib";
import { useHistoryState } from "./store";

const PAGE_SIZE = 50;

async function readHistory(channelId: string, anchor: Anchor | undefined): Promise<Message[]> {
  const page = unwrap(
    await messageApi.GET("/api/v1/channels/{channelId}/messages", {
      params: { path: { channelId }, query: { ...anchor, limit: String(PAGE_SIZE) } },
    }),
  );
  // `after` reads up to the newest message when the page is short
  if (anchor?.after) setReachesPresent(channelId, anchor, page.length < PAGE_SIZE);
  return page;
}

/**
 * The channel's history, newest page first; `fetchNextPage` loads older messages. After a jump to an older message
 * (`useJumpToMessage`) `fetchPreviousPage` loads newer ones, until `hasPreviousPage` is false. Realtime keeps it fresh.
 */
export function useMessages(channelId: string) {
  return useInfiniteQuery({
    queryKey: messageKeys.channel(channelId),
    queryFn: ({ pageParam }) => readHistory(channelId, pageParam),
    initialPageParam: undefined as Anchor | undefined,
    getNextPageParam: (page): Anchor | undefined => {
      const oldest = page.at(-1)?.id;
      return page.length < PAGE_SIZE || !oldest ? undefined : { before: oldest };
    },
    getPreviousPageParam: (page, _, anchor, anchors): Anchor | undefined => {
      if (isAtPresent(channelId, { pageParams: anchors })) return undefined;
      const newest = page.find((m) => m.id)?.id ?? anchor?.after ?? anchor?.around;
      return newest ? { after: newest } : undefined;
    },
    staleTime: Infinity,
  });
}

/** Scrolls a loaded message to the middle of the list and flashes it. False when it is not on the page. */
export function revealMessage(messageId: string): boolean {
  const element = document.getElementById(messageElementId(messageId));
  if (!element) return false;
  element.scrollIntoView({ block: "center" });
  element.animate(
    [{ backgroundColor: "color-mix(in oklab, var(--primary) 16%, transparent)" }, { backgroundColor: "transparent" }],
    { duration: 2200, easing: "ease-in" },
  );
  return true;
}

/** Waits until React has drawn a message, for up to about a second. */
async function revealWhenDrawn(messageId: string) {
  for (let frame = 0; frame < 60; frame++) {
    if (revealMessage(messageId)) return;
    await new Promise((resolve) => requestAnimationFrame(resolve));
  }
}

/**
 * Shows a message of the channel: scrolls to it when it is loaded, else replaces the history with the page around it
 * (older and newer pages then load on scroll). A message that is gone is marked deleted where replies point at it.
 */
export function useJumpToMessage(channelId: string) {
  const queryClient = useQueryClient();
  const setJumping = useHistoryState((s) => s.setJumping);
  return async (messageId: string) => {
    if (revealMessage(messageId)) return;
    setJumping(channelId, messageId);
    try {
      const key = messageKeys.channel(channelId);
      await queryClient.cancelQueries({ queryKey: key, exact: true });
      const anchor: Anchor = { around: messageId };
      const page = await readHistory(channelId, anchor);
      if (!page.some((m) => m.id === messageId)) {
        queryClient.setQueryData(messageKeys.one(channelId, messageId), null);
        return;
      }
      // `around` puts up to (limit - 1) / 2 newer messages before it; fewer means it reached the newest
      const newer = page.findIndex((m) => m.id === messageId);
      setReachesPresent(channelId, anchor, newer < (PAGE_SIZE - 1) >> 1);
      queryClient.setQueryData<MessagePages>(key, { pages: [page], pageParams: [anchor] });
      await revealWhenDrawn(messageId);
    } catch {
      // the reply stays where it was; clicking again retries
    } finally {
      setJumping(channelId, undefined);
    }
  };
}

/** Leaves older history: reloads the newest page. Resolves once it is loaded. */
export function useJumpToPresent(channelId: string) {
  const queryClient = useQueryClient();
  return async () => {
    useHistoryState.getState().setMissed(channelId, false);
    const key = messageKeys.channel(channelId);
    if (isAtPresent(channelId, queryClient.getQueryData<MessagePages>(key))) return;
    await queryClient.resetQueries({ queryKey: key, exact: true });
  };
}

/**
 * The message a reply points at: from the loaded history, else fetched on its own (`around` it, one message).
 * `null` when it no longer exists.
 */
export function useReferencedMessage(channelId: string, messageId: string | undefined) {
  const queryClient = useQueryClient();
  const loaded = messageId
    ? findMessage(queryClient.getQueryData<MessagePages>(messageKeys.channel(channelId)), messageId)
    : undefined;
  const fetched = useQuery({
    queryKey: messageKeys.one(channelId, messageId ?? ""),
    queryFn: async (): Promise<Message | null> => {
      const page = unwrap(
        await messageApi.GET("/api/v1/channels/{channelId}/messages", {
          params: { path: { channelId }, query: { around: messageId, limit: "1" } },
        }),
      );
      return page.find((m) => m.id === messageId) ?? null;
    },
    enabled: !!messageId && !loaded,
    staleTime: Infinity,
  });
  return loaded ?? fetched.data;
}

export type SendInput = { content: string; replyTo?: string; attachments: Attachment[]; nonce: string };

/** A nonce for one send: visible ASCII, at most 64 characters. Resending with the same nonce never duplicates. */
export function newNonce(): string {
  return crypto.randomUUID();
}

/** Sends with a client nonce; the message shows at once as "sending" and is replaced by the server's copy. */
export function useSendMessage(channelId: string) {
  const queryClient = useQueryClient();
  const userId = useSession((s) => s.userId) ?? undefined;
  return useMutation({
    mutationFn: async ({ content, replyTo, attachments, nonce }: SendInput) =>
      unwrap(
        await messageApi.POST("/api/v1/channels/{channelId}/messages", {
          params: { path: { channelId } },
          body: {
            content: content || undefined,
            replyTo,
            attachmentIds: attachments.flatMap((a) => a.id ?? []),
            nonce,
          },
        }),
      ),
    onMutate: ({ content, replyTo, attachments, nonce }) => {
      // a retry of a failed send replaces its failed copy (same nonce)
      upsertMessage(queryClient, {
        channelId,
        authorId: userId,
        content,
        replyTo,
        attachments,
        nonce,
        createdAt: new Date().toISOString(),
        state: "sending",
      });
    },
    onSuccess: ({ messageId }, { nonce }) =>
      // MESSAGE_CREATE may already have replaced the pending copy; then this matches nothing
      patchMessage(queryClient, channelId, (m) => !m.id && m.nonce === nonce, { id: messageId, state: undefined }),
    onError: (_, { nonce }) =>
      patchMessage(queryClient, channelId, (m) => !m.id && m.nonce === nonce, { state: "failed" }),
  });
}

/** Drops a send that failed, without retrying it. */
export function useDiscardFailed(channelId: string) {
  const queryClient = useQueryClient();
  return (nonce: string) => removeMessage(queryClient, channelId, (m) => !m.id && m.nonce === nonce);
}

export function useEditMessage(channelId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ message, content, kept }: { message: Message; content: string; kept: Attachment[] }) =>
      unwrap(
        await messageApi.PATCH("/api/v1/channels/{channelId}/messages/{messageId}", {
          params: { path: { channelId, messageId: message.id! } },
          body: { content, keptAttachmentIds: kept.flatMap((a) => a.id ?? []) },
        }),
      ),
    onSuccess: (result, { message, content, kept }) => {
      if (result.changed)
        patchMessage(queryClient, channelId, (m) => m.id === message.id, {
          content,
          attachments: kept,
          editedAt: new Date().toISOString(),
        });
    },
  });
}

/** The author deletes their message; the guild owner may delete any. */
export function useDeleteMessage(channelId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (messageId: string) =>
      unwrap(
        await messageApi.DELETE("/api/v1/channels/{channelId}/messages/{messageId}", {
          params: { path: { channelId, messageId } },
        }),
      ),
    onSuccess: (_, messageId) => removeMessage(queryClient, channelId, (m) => m.id === messageId),
  });
}

/**
 * Adds or takes back the viewer's reaction. It shows at once and is undone if the server refuses; clicks on the same
 * message are sent one after the other, so the last one wins on the server too.
 */
export function useReact(channelId: string, messageId: string) {
  const queryClient = useQueryClient();
  const userId = useSession((s) => s.userId);
  const apply = (emoji: string, added: boolean) =>
    userId && applyReaction(queryClient, { channelId, messageId, userId, emoji }, added, userId);
  return useMutation({
    scope: { id: `react-${messageId}` },
    mutationFn: async ({ emoji, add }: { emoji: string; add: boolean }) => {
      const path = "/api/v1/channels/{channelId}/messages/{messageId}/reactions/{emoji}/@me";
      const params = { path: { channelId, messageId, emoji } };
      return unwrap(await (add ? messageApi.PUT(path, { params }) : messageApi.DELETE(path, { params })));
    },
    onMutate: ({ emoji, add }) => void apply(emoji, add),
    onError: (_, { emoji, add }) => void apply(emoji, !add),
    onSuccess: (_, { emoji }) =>
      queryClient.invalidateQueries({ queryKey: messageKeys.reactionUsers(channelId, messageId, emoji) }),
  });
}

const REACTION_USERS = 10;

/** The first users who reacted with an emoji, by user id; asked for only while `enabled` (its tooltip is open). */
export function useReactionUsers(channelId: string, messageId: string, emoji: string, enabled: boolean) {
  return useQuery({
    queryKey: messageKeys.reactionUsers(channelId, messageId, emoji),
    queryFn: async () =>
      unwrap(
        await messageApi.GET("/api/v1/channels/{channelId}/messages/{messageId}/reactions/{emoji}", {
          params: { path: { channelId, messageId, emoji }, query: { limit: String(REACTION_USERS) } },
        }),
      ).flatMap((u) => u.userId ?? []),
    enabled,
    staleTime: Infinity,
  });
}

const REACTION_PAGE_SIZE = 25;

/** Everyone who reacted with an emoji, by user id; `fetchNextPage` loads more. */
export function useReactionUserPages(channelId: string, messageId: string, emoji: string) {
  return useInfiniteQuery({
    queryKey: messageKeys.reactionUserPages(channelId, messageId, emoji),
    queryFn: async ({ pageParam }) => {
      const userIds = unwrap(
        await messageApi.GET("/api/v1/channels/{channelId}/messages/{messageId}/reactions/{emoji}", {
          params: {
            path: { channelId, messageId, emoji },
            query: { after: pageParam, limit: String(REACTION_PAGE_SIZE) },
          },
        }),
      ).flatMap((u) => u.userId ?? []);
      return { userIds, next: userIds.length < REACTION_PAGE_SIZE ? undefined : userIds.at(-1) };
    },
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (page) => page.next,
    staleTime: Infinity,
  });
}

/**
 * The guild's owner takes away someone's reaction. Only the list changes here: the chip's count follows the
 * `MESSAGE_REACTION_REMOVE` that everyone gets, and would move twice if it were changed here too.
 */
export function useRemoveReaction(channelId: string, messageId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ emoji, userId }: { emoji: string; userId: string }) =>
      unwrap(
        await messageApi.DELETE("/api/v1/channels/{channelId}/messages/{messageId}/reactions/{emoji}/{userId}", {
          params: { path: { channelId, messageId, emoji, userId } },
        }),
      ),
    onSuccess: (_, { emoji, userId }) =>
      queryClient.setQueryData<ReactionUserPages>(
        messageKeys.reactionUserPages(channelId, messageId, emoji),
        (data) =>
          data && {
            ...data,
            pages: data.pages.map((page) => ({ ...page, userIds: page.userIds.filter((id) => id !== userId) })),
          },
      ),
  });
}

type CompleteResponse = components["schemas"]["CompleteResponse"];

/** Ticket → upload → complete for one file (docs/api.md, "Uploads"); answers the attachment to name in a send. */
export async function uploadAttachment(channelId: string, file: File): Promise<Attachment> {
  const { tickets } = unwrap(
    await messageApi.POST("/api/v1/channels/{channelId}/attachments", {
      params: { path: { channelId } },
      body: {
        files: [{ fileName: file.name, contentType: file.type || "application/octet-stream", size: file.size }],
      },
    }),
  );
  const ticket = tickets?.[0];
  if (!ticket?.attachmentId) throw new Error("No upload ticket");
  await uploadToTicket(ticket, file);
  const done: CompleteResponse = unwrap(
    await messageApi.POST("/api/v1/attachments/{attachmentId}/complete", {
      params: { path: { attachmentId: ticket.attachmentId } },
    }),
  );
  const { attachmentId, ...rest } = done;
  return { id: attachmentId ?? ticket.attachmentId, ...rest };
}
