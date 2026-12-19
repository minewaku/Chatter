import { Hash } from "lucide-react";
import { useEffect, useMemo, useRef } from "react";
import { useDiscardFailed, useMessages } from "../api";
import type { Message } from "../cache";
import { toRows } from "../lib";
import { MessageItem } from "./MessageItem";

function ChannelStart({ name }: { name: string }) {
  return (
    <div className="flex flex-col gap-3 px-5 pt-8 pb-4">
      <div className="relative h-24 w-28" aria-hidden>
        <div className="bg-primary text-ink absolute top-3 left-0 flex size-19 -rotate-10 items-center justify-center rounded-3xl">
          <Hash className="size-10" strokeWidth={2.6} />
        </div>
        <div className="bg-destructive absolute top-0 right-0 size-9 rotate-14 rounded-xl" />
        <div className="bg-info absolute right-3 bottom-0 size-5.5 rounded-md" />
      </div>
      <h2 className="text-[2rem] leading-tight font-bold tracking-tight">Welcome to #{name}</h2>
      <p className="text-muted-foreground text-ui">This is the start of the channel.</p>
    </div>
  );
}

/**
 * The history, oldest at the top. The scroller is `column-reverse`, so it starts at the bottom, stays there when new
 * messages arrive, and keeps its place when older ones load above.
 */
export function MessageList({
  channelId,
  channelName,
  ownerId,
  viewerIsOwner,
  onReply,
  onReacted,
  onRetry,
  editingId,
  onEditingChange,
}: {
  channelId: string;
  channelName: string;
  ownerId: string | undefined;
  viewerIsOwner: boolean;
  onReply: (message: Message) => void;
  onReacted: () => void;
  onRetry: (message: Message) => void;
  editingId: string | undefined;
  onEditingChange: (messageId: string | undefined) => void;
}) {
  const history = useMessages(channelId);
  const discard = useDiscardFailed(channelId);
  const top = useRef<HTMLDivElement>(null);
  const { hasNextPage, isFetchingNextPage, fetchNextPage } = history;

  const rows = useMemo(() => toRows((history.data?.pages ?? []).flat().reverse()), [history.data]);

  // load older messages when the top comes into view
  useEffect(() => {
    const target = top.current;
    if (!target || !hasNextPage) return;
    const observer = new IntersectionObserver(
      ([entry]) => entry?.isIntersecting && !isFetchingNextPage && void fetchNextPage(),
      { rootMargin: "600px 0px 0px 0px" },
    );
    observer.observe(target);
    return () => observer.disconnect();
  }, [hasNextPage, isFetchingNextPage, fetchNextPage]);

  return (
    <div className="flex min-h-0 flex-1 flex-col-reverse overflow-y-auto" data-testid="message-list">
      <div className="flex flex-col pt-4 pb-2">
        <div ref={top} />
        {history.isPending ? (
          <p className="text-muted-foreground px-5 py-8 text-sm">Loading messages…</p>
        ) : history.isError ? (
          <p className="text-pink-soft px-5 py-8 text-sm" role="alert">
            Could not load the messages.{" "}
            <button type="button" className="text-info hover:underline" onClick={() => void history.refetch()}>
              Try again
            </button>
          </p>
        ) : hasNextPage ? (
          <p className="text-faint-foreground px-5 py-4 text-center text-xs">Loading older messages…</p>
        ) : (
          <ChannelStart name={channelName} />
        )}
        <ol aria-label={`Messages in #${channelName}`} className="flex flex-col">
          {rows.map((row) =>
            row.kind === "day" ? (
              <li key={row.key} className="flex items-center gap-3 px-5 py-2" aria-label={row.label}>
                <span className="bg-border h-px flex-1" />
                <span className="bg-primary text-ink rounded-full px-2.5 py-0.5 text-[0.6875rem] font-bold tracking-[0.06em] uppercase">
                  {row.label}
                </span>
                <span className="bg-border h-px flex-1" />
              </li>
            ) : (
              <li key={row.key}>
                <MessageItem
                  message={row.message}
                  channelId={channelId}
                  continued={row.continued}
                  authorIsOwner={!!ownerId && row.message.authorId === ownerId}
                  viewerIsOwner={viewerIsOwner}
                  onReply={onReply}
                  onReacted={onReacted}
                  onRetry={onRetry}
                  onDiscard={(m) => m.nonce && discard(m.nonce)}
                  editing={!!row.message.id && row.message.id === editingId}
                  onEditingChange={(on) => onEditingChange(on ? row.message.id : undefined)}
                />
              </li>
            ),
          )}
        </ol>
      </div>
    </div>
  );
}
