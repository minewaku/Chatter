import { Hash } from "lucide-react";
import { useEffect, useLayoutEffect, useMemo, useRef } from "react";
import { useDiscardFailed, useMessages } from "../api";
import { cn } from "@/shared/lib/utils";
import type { Message } from "../cache";
import { toRows } from "../lib";
import { useHistoryState } from "../store";
import { MessageItem } from "./MessageItem";

function ChannelStart({ name }: { name: string }) {
  return (
    <div className="flex flex-col gap-3 px-5 pt-8 pb-4 max-md:px-4">
      <div className="relative h-24 w-28" aria-hidden>
        <div className="bg-primary text-ink absolute top-3 left-0 flex size-19 -rotate-10 items-center justify-center rounded-3xl">
          <Hash className="size-10" strokeWidth={2.6} />
        </div>
        <div className="bg-destructive absolute top-0 right-0 size-9 rotate-14 rounded-xl" />
        <div className="bg-info absolute right-3 bottom-0 size-5.5 rounded-md" />
      </div>
      <h2 className="text-[2rem] font-bold tracking-tight break-words max-md:text-[1.75rem]">Welcome to #{name}</h2>
      <p className="text-muted-foreground text-ui">This is the start of the channel.</p>
    </div>
  );
}

/** The row at the top edge of the scroller and where it is, to keep it in place when newer messages load below. */
type Anchor = { row: Element; top: number };

function rowAtTop(scroller: HTMLElement): Anchor | undefined {
  const box = scroller.getBoundingClientRect();
  const row = document.elementFromPoint(box.left + box.width / 2, box.top + 8)?.closest("li");
  return row && scroller.contains(row) ? { row, top: row.getBoundingClientRect().top } : undefined;
}

/**
 * The history, oldest at the top. The scroller is `column-reverse`, so it starts at the bottom, stays there when new
 * messages arrive, and keeps its place when older ones load above. After a jump to an older message, newer ones load
 * below as the bottom comes into view; those would push the view, so it is held on the row at its top.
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
  const bottom = useRef<HTMLDivElement>(null);
  const scroller = useRef<HTMLDivElement>(null);
  const anchor = useRef<Anchor | undefined>(undefined);
  const { hasNextPage, isFetchingNextPage, fetchNextPage } = history;
  const { hasPreviousPage, isFetchingPreviousPage, fetchPreviousPage } = history;
  const newestAnchor = history.data?.pageParams[0];
  const setMissed = useHistoryState((s) => s.setMissed);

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

  // load newer messages when the bottom comes into view (only after a jump to older history)
  useEffect(() => {
    const target = bottom.current;
    if (!target || !hasPreviousPage) return;
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry?.isIntersecting || isFetchingPreviousPage || !scroller.current) return;
        anchor.current = rowAtTop(scroller.current);
        void fetchPreviousPage();
      },
      { rootMargin: "0px 0px 600px 0px" },
    );
    observer.observe(target);
    return () => observer.disconnect();
  }, [hasPreviousPage, isFetchingPreviousPage, fetchPreviousPage]);

  // a newer page was added below: move the view back so the row at its top stays where it was
  const shownAnchor = useRef(newestAnchor);
  useLayoutEffect(() => {
    if (shownAnchor.current === newestAnchor) return;
    shownAnchor.current = newestAnchor;
    const kept = anchor.current;
    anchor.current = undefined;
    if (!kept || !scroller.current || !kept.row.isConnected) return;
    scroller.current.scrollTop += kept.row.getBoundingClientRect().top - kept.top;
  }, [newestAnchor]);

  // back at the newest messages: what was missed is on the page now
  useEffect(() => {
    if (history.isSuccess && !hasPreviousPage) setMissed(channelId, false);
  }, [history.isSuccess, hasPreviousPage, channelId, setMissed]);

  // the newest page was reloaded ("Jump to present", a send from older history): show its end
  useLayoutEffect(() => {
    if (newestAnchor === undefined && scroller.current) scroller.current.scrollTop = 0;
  }, [newestAnchor, history.isPending]);

  return (
    <div
      ref={scroller}
      onScroll={(e) => {
        if (isFetchingPreviousPage) anchor.current = rowAtTop(e.currentTarget);
      }}
      className="flex min-h-0 flex-1 flex-col-reverse overflow-y-auto"
      data-testid="message-list"
    >
      {/* on a phone the typing line, or the taller button back to the present, floats over the end */}
      <div className={cn("flex flex-col py-4", hasPreviousPage ? "max-md:pb-19" : "max-md:pb-8.5")}>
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
              <li key={row.key} className="flex items-center gap-3 px-5 py-2 max-md:px-4" aria-label={row.label}>
                <span className="bg-border h-px flex-1" />
                <span className="bg-primary text-ink rounded-full px-2.5 py-[3px] text-[0.6875rem] font-bold tracking-[0.06em] uppercase">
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
        {hasPreviousPage && (
          <p ref={bottom} className="text-faint-foreground px-5 py-4 text-center text-xs">
            Loading newer messages…
          </p>
        )}
      </div>
    </div>
  );
}
