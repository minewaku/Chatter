import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { messageApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";
import { useSession } from "@/shared/api/session";
import { uploadToTicket } from "@/shared/api/upload";
import type { components } from "@/shared/api/schema/message";
import {
  type Attachment,
  findMessage,
  type Message,
  messageKeys,
  type MessagePages,
  patchMessage,
  removeMessage,
  upsertMessage,
} from "./cache";

const PAGE_SIZE = 50;

/** The channel's history, newest page first; `fetchNextPage` loads older messages. Realtime keeps it fresh. */
export function useMessages(channelId: string) {
  return useInfiniteQuery({
    queryKey: messageKeys.channel(channelId),
    queryFn: async ({ pageParam }): Promise<Message[]> =>
      unwrap(
        await messageApi.GET("/api/v1/channels/{channelId}/messages", {
          params: { path: { channelId }, query: { before: pageParam, limit: String(PAGE_SIZE) } },
        }),
      ),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (page) => (page.length < PAGE_SIZE ? undefined : page[page.length - 1]?.id),
    staleTime: Infinity,
  });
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
