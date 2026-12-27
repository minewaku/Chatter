import { CornerUpLeft, Loader2, Pencil, SmilePlus, Trash2, Users } from "lucide-react";
import { type KeyboardEvent, type ReactNode, useEffect, useRef, useState } from "react";
import { OwnerBadge, ProfilePopover } from "@/features/guilds";
import { UserAvatar, useDisplayName } from "@/features/profile";
import { useSession } from "@/shared/api/session";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { useLongPress } from "@/shared/hooks/useLongPress";
import { nameTintFor } from "@/shared/lib/tint";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { useDeleteMessage, useEditMessage, useJumpToMessage, useReact, useReferencedMessage } from "../api";
import type { Message } from "../cache";
import { formatTime, messageElementId } from "../lib";
import { useHistoryState } from "../store";
import { EmojiPicker, EmojiSheet } from "./EmojiPicker";
import { MessageActionsSheet } from "./MessageActionsSheet";
import { Attachments, MessageText } from "./MessageContent";
import { MAX_REACTIONS, Reactions } from "./Reactions";
import { ReactionsDialog } from "./ReactionsDialog";

function ToolButton({ label, onClick, children }: { label: string; onClick: () => void; children: ReactNode }) {
  return (
    <Tooltip>
      <TooltipTrigger asChild>
        <Button variant="ghost" size="icon-sm" className="size-7.5 rounded-sm" aria-label={label} onClick={onClick}>
          {children}
        </Button>
      </TooltipTrigger>
      <TooltipContent>{label}</TooltipContent>
    </Tooltip>
  );
}

/**
 * "↩ replying to @Name  first words…"; clicking it shows the original, loading the history around it when it is not
 * loaded. A deleted original is plain text.
 */
function ReplyReference({ channelId, messageId }: { channelId: string; messageId: string }) {
  const original = useReferencedMessage(channelId, messageId);
  const name = useDisplayName(original?.authorId);
  const jump = useJumpToMessage(channelId);
  const loading = useHistoryState((s) => s.jumping[channelId] === messageId);
  const className = "text-muted-foreground flex max-w-full min-w-0 items-center gap-1.5 text-[0.8125rem]";
  if (original === null)
    return (
      <p className={className}>
        <CornerUpLeft className="size-3.5 shrink-0" aria-hidden />
        <span className="italic">Original message was deleted</span>
      </p>
    );
  return (
    <button
      type="button"
      onClick={() => void jump(messageId)}
      aria-busy={loading}
      className={cn(className, "hover:text-foreground group/reply")}
    >
      {loading ? (
        <Loader2 className="size-3.5 shrink-0 animate-spin" aria-hidden />
      ) : (
        <CornerUpLeft className="size-3.5 shrink-0" aria-hidden />
      )}
      {original ? (
        <>
          <span className="shrink-0 max-md:hidden">replying to</span>
          <span className={cn("shrink-0", nameTintFor(original.authorId))}>@{name}</span>
          <span className="text-faint-foreground group-hover/reply:text-muted-foreground truncate">
            {loading ? "Loading the message…" : original.content || "attachment"}
          </span>
        </>
      ) : (
        <span>replying to a message</span>
      )}
    </button>
  );
}

function EditBox({ message, channelId, onDone }: { message: Message; channelId: string; onDone: () => void }) {
  const [text, setText] = useState(message.content ?? "");
  const [kept, setKept] = useState(message.attachments ?? []);
  const phone = useIsPhone();
  const edit = useEditMessage(channelId);
  const textbox = useRef<HTMLTextAreaElement>(null);
  const empty = !text.trim() && kept.length === 0;
  const save = () => {
    const content = text.trim();
    if (content === (message.content ?? "") && kept.length === (message.attachments?.length ?? 0)) return onDone();
    if (empty) return;
    edit.mutate({ message, content, kept }, { onSuccess: onDone });
  };
  const onKeyDown = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    // on a phone Enter breaks the line, and the buttons below save or cancel
    if (e.key === "Enter" && !phone && !e.shiftKey && !e.nativeEvent.isComposing) {
      e.preventDefault();
      save();
    }
  };
  // a removed attachment takes its focused button with it: give the keyboard back to the text
  const remove = (id: string | undefined) => {
    setKept((list) => list.filter((a) => a.id !== id));
    textbox.current?.focus();
  };
  const problem = (
    <>
      {empty && (
        <span className="text-pink-soft md:ml-2">A message needs text or an attachment; delete it instead.</span>
      )}
      {edit.isError && <span className="text-pink-soft md:ml-2">Could not save the change. Try again.</span>}
    </>
  );
  return (
    // Escape cancels from anywhere in the box, not only the text
    <div className="flex flex-col gap-1.5" onKeyDown={(e) => e.key === "Escape" && onDone()}>
      <textarea
        ref={textbox}
        autoFocus
        aria-label="Edit message"
        value={text}
        maxLength={4000}
        onChange={(e) => setText(e.target.value)}
        onKeyDown={onKeyDown}
        onFocus={(e) => e.currentTarget.setSelectionRange(e.currentTarget.value.length, e.currentTarget.value.length)}
        className="bg-secondary border-input focus:border-primary text-ui max-md:border-primary max-md:bg-background field-sizing-content max-h-80 min-h-11 w-full resize-none rounded-xl border-[1.5px] px-3.5 py-2.5 outline-none max-md:mt-1 max-md:border-2 max-md:text-base max-md:leading-snug"
      />
      <Attachments channelId={channelId} attachments={kept} onRemove={(attachment) => remove(attachment.id)} />
      {phone ? (
        <>
          <div className="text-xs">{problem}</div>
          <div className="flex justify-end gap-2">
            <Button variant="ghost" className="h-11 rounded-xl text-base font-bold" onClick={onDone}>
              Cancel
            </Button>
            <Button
              className="h-11 rounded-xl px-5.5 text-base shadow-none"
              disabled={empty || edit.isPending}
              onClick={save}
            >
              Save
            </Button>
          </div>
        </>
      ) : (
        <div className="text-faint-foreground text-xs">
          escape to{" "}
          <button type="button" className="text-info hover:underline" onClick={onDone}>
            cancel
          </button>{" "}
          · enter to{" "}
          <button type="button" className="text-info hover:underline" onClick={save}>
            save
          </button>
          {problem}
        </div>
      )}
    </div>
  );
}

/**
 * One message. A "continued" message (same author, a few minutes later) drops the avatar and name. Hovering shows
 * react, who reacted, reply, and for the author edit and delete; the guild owner may delete any message. Whether it is being edited is
 * decided by the channel, so the composer can start an edit too (arrow up). On a phone a long press opens the actions in a
 * sheet instead.
 */
export function MessageItem({
  message,
  channelId,
  continued,
  authorIsOwner,
  viewerIsOwner,
  onReply,
  onReacted,
  onRetry,
  onDiscard,
  editing,
  onEditingChange,
}: {
  message: Message;
  channelId: string;
  continued: boolean;
  authorIsOwner: boolean;
  viewerIsOwner: boolean;
  onReply: (message: Message) => void;
  onReacted: () => void;
  onRetry: (message: Message) => void;
  onDiscard: (message: Message) => void;
  editing: boolean;
  onEditingChange: (editing: boolean) => void;
}) {
  const self = useSession((s) => s.userId);
  const name = useDisplayName(message.authorId);
  const article = useRef<HTMLElement>(null);
  const [deleting, setDeleting] = useState(false);
  const [picking, setPicking] = useState(false);
  const phone = useIsPhone();
  const [acting, setActing] = useState(false);
  const [viewingReactions, setViewingReactions] = useState(false);
  const remove = useDeleteMessage(channelId);
  const react = useReact(channelId, message.id ?? "");
  const sent = !!message.id;
  const reactions = message.reactions ?? [];
  const pick = (emoji: string) => {
    if (!reactions.some((r) => r.emoji === emoji && r.me)) react.mutate({ emoji, add: true });
  };

  // an edit started from the composer may be off screen
  useEffect(() => {
    if (editing) article.current?.scrollIntoView({ block: "nearest" });
  }, [editing]);
  const mine = message.authorId === self;
  const longPress = useLongPress(phone && sent && !editing ? () => setActing(true) : undefined);

  const body = (
    <>
      {editing ? (
        <EditBox message={message} channelId={channelId} onDone={() => onEditingChange(false)} />
      ) : (
        message.content && (
          <div className="flex flex-wrap items-baseline gap-x-1.5">
            <MessageText content={message.content} />
            {message.editedAt && <span className="text-faint-foreground text-[0.6875rem]">(edited)</span>}
          </div>
        )
      )}
      {!editing && <Attachments channelId={channelId} attachments={message.attachments ?? []} />}
      {message.id && reactions.length > 0 && (
        <Reactions
          channelId={channelId}
          messageId={message.id}
          reactions={reactions}
          onToggle={(emoji, add) => react.mutate({ emoji, add })}
          onPick={pick}
          onPicked={onReacted}
        />
      )}
      {react.isError && (
        <p className="text-pink-soft text-xs" role="alert">
          Could not change your reaction. Try again.
        </p>
      )}
      {message.state === "failed" && (
        <div className="text-pink-soft flex items-center gap-2 text-xs font-semibold" role="alert">
          Not sent.
          <button type="button" className="text-info hover:underline" onClick={() => onRetry(message)}>
            Retry
          </button>
          <button type="button" className="text-faint-foreground hover:underline" onClick={() => onDiscard(message)}>
            Discard
          </button>
        </div>
      )}
    </>
  );

  return (
    <article
      ref={article}
      id={message.id ? messageElementId(message.id) : undefined}
      aria-label={`${name}: ${message.content ?? ""}`}
      data-testid="message"
      {...longPress}
      className={cn(
        "group hover:bg-message-hover focus-within:bg-message-hover relative flex gap-3.5 px-5 max-md:gap-3 max-md:px-4",
        // holding a finger opens the actions, not the text selection
        phone && !editing && "select-none [-webkit-touch-callout:none]",
        continued ? "py-0.5" : "mt-1 py-2 max-md:mt-0",
        message.state === "sending" && "opacity-60",
        (editing || acting) && "bg-message-hover",
      )}
    >
      {continued ? (
        <time className="text-faint-foreground w-10 shrink-0 pt-0.5 text-right text-[0.6875rem] opacity-0 group-hover:opacity-100 max-md:w-9.5">
          {formatTime(message.createdAt)}
        </time>
      ) : (
        <ProfilePopover userId={message.authorId} name={name} side="right">
          {/* the name next to it is the keyboard's way to the same profile */}
          <button type="button" tabIndex={-1} aria-label={`Profile of ${name}`} className="self-start">
            <UserAvatar userId={message.authorId} className="size-10 max-md:size-9.5" />
          </button>
        </ProfilePopover>
      )}
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        {message.replyTo && <ReplyReference channelId={channelId} messageId={message.replyTo} />}
        {!continued && (
          <div className="flex items-baseline gap-2">
            <ProfilePopover userId={message.authorId} name={name} side="right">
              <button
                type="button"
                className={cn(
                  "text-left font-bold underline-offset-3 hover:underline data-[state=open]:underline",
                  nameTintFor(message.authorId),
                )}
              >
                {name}
              </button>
            </ProfilePopover>
            {authorIsOwner && <OwnerBadge />}
            <time className="text-faint-foreground text-xs" dateTime={message.createdAt}>
              {formatTime(message.createdAt)}
            </time>
          </div>
        )}
        {body}
      </div>
      {sent && !editing && !phone && (
        <div
          className={cn(
            "bg-card border-input absolute -top-3.5 right-5 flex gap-0.5 rounded-xl border p-[3px] group-focus-within:visible group-hover:visible",
            // the picker hangs on this bar, also while it fades out: without a box it would jump to the corner
            picking ? "visible" : "invisible",
          )}
        >
          {(reactions.length < MAX_REACTIONS || picking) && (
            <EmojiPicker
              label="Add reaction"
              open={picking}
              onOpenChange={setPicking}
              onPick={pick}
              onPicked={onReacted}
            >
              <Button variant="ghost" size="icon-sm" className="size-7.5 rounded-sm">
                <SmilePlus className="size-4.5" />
              </Button>
            </EmojiPicker>
          )}
          {reactions.length > 0 && (
            <ToolButton label="View reactions" onClick={() => setViewingReactions(true)}>
              <Users className="size-4.5" />
            </ToolButton>
          )}
          <ToolButton label="Reply" onClick={() => onReply(message)}>
            <CornerUpLeft className="size-4.5" />
          </ToolButton>
          {mine && (
            <ToolButton label="Edit" onClick={() => onEditingChange(true)}>
              <Pencil className="size-4" />
            </ToolButton>
          )}
          {(mine || viewerIsOwner) && (
            <ToolButton label="Delete" onClick={() => setDeleting(true)}>
              <Trash2 className="text-pink-soft size-4" />
            </ToolButton>
          )}
        </div>
      )}
      {acting && (
        <MessageActionsSheet
          message={message}
          onClose={() => setActing(false)}
          onReact={(emoji, add) => react.mutate({ emoji, add })}
          onMoreEmoji={() => setPicking(true)}
          onReply={() => onReply(message)}
          onViewReactions={reactions.length > 0 ? () => setViewingReactions(true) : undefined}
          onEdit={mine ? () => onEditingChange(true) : undefined}
          onDelete={mine || viewerIsOwner ? () => setDeleting(true) : undefined}
        />
      )}
      {phone && picking && <EmojiSheet onClose={() => setPicking(false)} onPick={pick} />}
      {viewingReactions && (
        <ReactionsDialog
          channelId={channelId}
          message={message}
          viewerIsOwner={viewerIsOwner}
          onClose={() => setViewingReactions(false)}
        />
      )}
      {deleting && (
        <ConfirmDialog
          open
          onOpenChange={(open) => !open && setDeleting(false)}
          title="Delete message?"
          description={mine ? "This cannot be undone." : `This deletes ${name}'s message for everyone.`}
          confirmLabel="Delete"
          pending={remove.isPending}
          error={remove.isError ? "Could not delete the message. Try again." : undefined}
          onConfirm={() => remove.mutate(message.id!, { onSuccess: () => setDeleting(false) })}
        />
      )}
    </article>
  );
}
