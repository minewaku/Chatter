import { useRef, useState } from "react";
import { useSession } from "@/shared/api/session";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { type SendInput, useJumpToPresent, useMessages, useSendMessage } from "../api";
import type { Message } from "../cache";
import { Composer } from "./Composer";
import { MessageList } from "./MessageList";

/** The open channel: its history and the composer. Keyed by channel, so switching channels starts fresh. */
export function ChannelMessages({
  channelId,
  channelName,
  ownerId,
  viewerIsOwner,
}: {
  channelId: string;
  channelName: string;
  ownerId: string | undefined;
  viewerIsOwner: boolean;
}) {
  const [replyTo, setReplyTo] = useState<Message | undefined>();
  const [editingId, setEditingId] = useState<string>();
  const phone = useIsPhone();
  const composer = useRef<HTMLTextAreaElement>(null);
  const self = useSession((s) => s.userId);
  const history = useMessages(channelId);
  const send = useSendMessage(channelId);
  const jumpToPresent = useJumpToPresent(channelId);

  // a message is sent from the newest messages: leave older history first, so it shows where it lands
  const submit = async (input: SendInput) => {
    if (history.hasPreviousPage) await jumpToPresent();
    send.mutate(input);
  };

  // pages hold the newest message first; only a sent message can be edited
  const editLast = () => {
    const last = (history.data?.pages ?? []).flat().find((m) => m.id && m.authorId === self);
    if (!last?.id) return false;
    setEditingId(last.id);
    return true;
  };
  // on a phone the focus would open the keyboard, which nobody asked for
  const focusComposer = () => !phone && composer.current?.focus();
  // when an edit ends the keyboard goes back to the composer
  const changeEditing = (messageId: string | undefined) => {
    setEditingId(messageId);
    if (!messageId) focusComposer();
  };
  const retry = (message: Message) =>
    message.nonce &&
    void submit({
      content: message.content ?? "",
      replyTo: message.replyTo,
      attachments: message.attachments ?? [],
      nonce: message.nonce,
    });

  return (
    <>
      <MessageList
        channelId={channelId}
        channelName={channelName}
        ownerId={ownerId}
        viewerIsOwner={viewerIsOwner}
        onReply={setReplyTo}
        onReacted={focusComposer}
        onRetry={retry}
        editingId={editingId}
        onEditingChange={changeEditing}
      />
      <Composer
        channelId={channelId}
        channelName={channelName}
        replyTo={replyTo}
        onCancelReply={() => setReplyTo(undefined)}
        onSend={(input) => void submit(input)}
        onEditLast={editLast}
        inputRef={composer}
      />
    </>
  );
}
