import { ChevronLeft, ChevronRight, LoaderCircle, Smile, X } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import { UserAvatar, useDisplayName } from "@/features/profile";
import { nameTintFor } from "@/shared/lib/tint";
import { toast } from "@/shared/lib/toast";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { FormAlert } from "@/shared/ui/form-field";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/shared/ui/tabs";
import { useReactionUserPages, useRemoveReaction } from "../api";
import type { Message, Reaction } from "../cache";

/** One tab per emoji. With more than fit, the row scrolls and a button at either end moves it. */
function EmojiTabs({ reactions }: { reactions: Reaction[] }) {
  const list = useRef<HTMLDivElement>(null);
  const [more, setMore] = useState({ before: false, after: false });
  const measure = useCallback(() => {
    const el = list.current;
    if (!el) return;
    const before = el.scrollLeft > 1;
    const after = el.scrollLeft + el.clientWidth < el.scrollWidth - 1;
    setMore((m) => (m.before === before && m.after === after ? m : { before, after }));
  }, []);
  // counts and emoji change while the dialog is open
  useEffect(measure, [measure, reactions]);
  const scroll = (direction: 1 | -1) =>
    list.current?.scrollBy({ left: direction * list.current.clientWidth * 0.7, behavior: "smooth" });
  // the arrow keys already walk the tabs, so the buttons are for the mouse only
  const arrow = "bg-secondary text-foreground hover:bg-input flex size-10 items-center justify-center rounded-md";
  const edge = "pointer-events-none absolute inset-y-0 flex w-21 items-center from-ink from-50% to-transparent";
  return (
    <div className="relative min-w-0">
      <TabsList
        ref={list}
        aria-label="Emoji"
        onScroll={measure}
        className="scroll-px-21 [scrollbar-width:none] overflow-x-auto"
      >
        {reactions.map(({ emoji = "", count = 0 }) => (
          <TabsTrigger
            key={emoji}
            value={emoji}
            aria-label={`${emoji} ${count}`}
            className="flex-none px-3.5 max-md:px-4"
          >
            <span className="font-emoji text-lg leading-none">{emoji}</span>
            {count}
          </TabsTrigger>
        ))}
      </TabsList>
      {more.before && (
        <div className={cn(edge, "left-0 rounded-l-xl bg-linear-to-r pl-1")}>
          <button
            type="button"
            tabIndex={-1}
            aria-label="Previous emoji"
            className={cn(arrow, "pointer-events-auto")}
            onClick={() => scroll(-1)}
          >
            <ChevronLeft className="size-4.5" strokeWidth={2.4} />
          </button>
        </div>
      )}
      {more.after && (
        <div className={cn(edge, "right-0 justify-end rounded-r-xl bg-linear-to-l pr-1")}>
          <button
            type="button"
            tabIndex={-1}
            aria-label="More emoji"
            className={cn(arrow, "pointer-events-auto")}
            onClick={() => scroll(1)}
          >
            <ChevronRight className="size-4.5" strokeWidth={2.4} />
          </button>
        </div>
      )}
    </div>
  );
}

function ReactionUserRow({
  userId,
  onRemove,
  pending,
}: {
  userId: string;
  /** Only the guild's owner can remove a reaction. */
  onRemove?: () => void;
  pending: boolean;
}) {
  const name = useDisplayName(userId);
  return (
    <li
      className="group hover:bg-muted focus-within:bg-muted flex h-12 shrink-0 items-center gap-3 rounded-lg px-2 max-md:h-14 max-md:text-base"
      data-testid="reaction-user"
    >
      <UserAvatar userId={userId} className="max-md:size-9.5" />
      <span className={cn("min-w-0 flex-1 truncate font-semibold", nameTintFor(userId))}>{name}</span>
      {onRemove && (
        <Button
          variant="destructive"
          size="sm"
          disabled={pending}
          aria-label={`Remove ${name}’s reaction`}
          onClick={onRemove}
          className="max-md:border-destructive-border max-md:bg-destructive-surface max-md:text-pink-soft h-8 px-3 text-[0.8125rem] opacity-0 shadow-none group-hover:opacity-100 focus-visible:opacity-100 group-hover:disabled:opacity-50 max-md:h-11 max-md:rounded-xl max-md:border-2 max-md:text-sm max-md:opacity-100"
        >
          <X strokeWidth={2.6} /> Remove
        </Button>
      )}
    </li>
  );
}

/** Who reacted with one emoji, 25 at a time; the next ones load when the end of the list comes into view. */
function ReactionUsers({
  channelId,
  messageId,
  emoji,
  canRemove,
}: {
  channelId: string;
  messageId: string;
  emoji: string;
  canRemove: boolean;
}) {
  const list = useReactionUserPages(channelId, messageId, emoji);
  const remove = useRemoveReaction(channelId, messageId);
  const end = useRef<HTMLLIElement>(null);
  const { hasNextPage, isFetching, isFetchNextPageError, fetchNextPage } = list;

  useEffect(() => {
    const target = end.current;
    // after a failure the viewer asks again, or the list would retry for as long as its end is in view
    if (!target || !hasNextPage || isFetching || isFetchNextPageError) return;
    const observer = new IntersectionObserver(([entry]) => entry?.isIntersecting && void fetchNextPage());
    observer.observe(target);
    return () => observer.disconnect();
  }, [hasNextPage, isFetching, isFetchNextPageError, fetchNextPage]);

  const retry = (again: () => void) => (
    <button type="button" className="text-info hover:underline" onClick={again}>
      Try again
    </button>
  );
  return (
    <div className="flex flex-col gap-4.5">
      <FormAlert message={remove.isError ? "Could not remove the reaction. Try again." : undefined} />
      <ul
        aria-label="People who reacted"
        className="-mx-2 flex h-62 flex-col gap-0.5 overflow-y-auto max-md:h-56 max-md:gap-0"
      >
        {list.data?.pages
          .flatMap((page) => page.userIds)
          .map((userId) => (
            <ReactionUserRow
              key={userId}
              userId={userId}
              pending={remove.isPending}
              onRemove={
                canRemove
                  ? () => remove.mutate({ emoji, userId }, { onSuccess: () => toast.success("Reaction removed") })
                  : undefined
              }
            />
          ))}
        {list.isPending || hasNextPage ? (
          <li
            ref={end}
            className="text-faint-foreground flex h-11 shrink-0 items-center justify-center gap-2 text-xs"
            aria-live="polite"
          >
            {isFetchNextPageError ? (
              <span>Could not load more. {retry(() => void fetchNextPage())}</span>
            ) : (
              <>
                <LoaderCircle className="text-primary size-3.5 animate-spin" strokeWidth={2.6} aria-hidden />
                {list.isPending ? "Loading…" : "Loading more…"}
              </>
            )}
          </li>
        ) : (
          list.isError &&
          !list.data && (
            <li className="text-pink-soft px-2 py-3 text-sm" role="alert">
              Could not load who reacted. {retry(() => void list.refetch())}
            </li>
          )
        )}
      </ul>
    </div>
  );
}

/** Everyone who reacted to a message, one tab per emoji. The guild's owner can take a reaction away. */
export function ReactionsDialog({
  channelId,
  message,
  viewerIsOwner,
  onClose,
}: {
  channelId: string;
  message: Message;
  viewerIsOwner: boolean;
  onClose: () => void;
}) {
  const author = useDisplayName(message.authorId);
  const reactions = message.reactions ?? [];
  const [chosen, setChosen] = useState<string>();
  // the chosen emoji goes away with its last reaction
  const selected = (reactions.find((r) => r.emoji === chosen) ?? reactions[0])?.emoji;
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="grid-cols-1 gap-4.5">
        <DialogHeader icon={<Smile strokeWidth={2.4} />} tone="warning">
          <DialogTitle>Reactions</DialogTitle>
          <DialogDescription className="truncate max-md:line-clamp-3 max-md:whitespace-normal">
            <strong className={cn("font-semibold", nameTintFor(message.authorId))}>{author}</strong>{" "}
            {message.content || "attachment"}
          </DialogDescription>
        </DialogHeader>
        {selected && message.id ? (
          <Tabs value={selected} onValueChange={setChosen} className="min-w-0 gap-4.5">
            <EmojiTabs reactions={reactions} />
            <TabsContent key={selected} value={selected} tabIndex={-1}>
              <ReactionUsers channelId={channelId} messageId={message.id} emoji={selected} canRemove={viewerIsOwner} />
            </TabsContent>
          </Tabs>
        ) : (
          <p className="text-muted-foreground text-sm">No reactions left on this message.</p>
        )}
      </DialogContent>
    </Dialog>
  );
}
