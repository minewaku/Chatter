import { useState } from "react";
import { useSendMessage } from "../api";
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
  const send = useSendMessage(channelId);
  const retry = (message: Message) =>
    message.nonce &&
    send.mutate({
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
        onRetry={retry}
      />
      <Composer
        channelId={channelId}
        channelName={channelName}
        replyTo={replyTo}
        onCancelReply={() => setReplyTo(undefined)}
        onSend={(input) => send.mutate(input)}
      />
    </>
  );
}
