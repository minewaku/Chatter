import { CornerUpLeft, Pencil, SmilePlus, Trash2, Users } from "lucide-react";
import { UserAvatar, useDisplayName } from "@/features/profile";
import { nameTintFor } from "@/shared/lib/tint";
import { cn } from "@/shared/lib/utils";
import { Dialog, DialogContent, DialogTitle } from "@/shared/ui/dialog";
import { SheetMenu, SheetMenuItem } from "@/shared/ui/sheet-menu";
import type { Message } from "../cache";
import { MAX_REACTIONS } from "./Reactions";

const QUICK_EMOJI = ["👍", "😂", "🎉", "👀", "🦉"];
const tile = "flex size-12 items-center justify-center rounded-xl disabled:opacity-40";

/**
 * A message's actions on a phone, opened by a long press in place of the hover toolbar. `onReact` adds or takes back
 * the viewer's reaction; actions left out are not offered. Every choice closes the sheet.
 */
export function MessageActionsSheet({
  message,
  onClose,
  onReact,
  onMoreEmoji,
  onReply,
  onViewReactions,
  onEdit,
  onDelete,
}: {
  message: Message;
  onClose: () => void;
  onReact: (emoji: string, add: boolean) => void;
  onMoreEmoji: () => void;
  onReply: () => void;
  onViewReactions?: () => void;
  onEdit?: () => void;
  onDelete?: () => void;
}) {
  const name = useDisplayName(message.authorId);
  const reactions = message.reactions ?? [];
  const full = reactions.length >= MAX_REACTIONS;
  const then = (action: () => void) => () => {
    onClose();
    action();
  };
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent
        showCloseButton={false}
        aria-describedby={undefined}
        className="grid-cols-1 max-md:gap-4"
        // focus follows the action (the reply field, the edit box, the next dialog), not back to the page
        onCloseAutoFocus={(e) => e.preventDefault()}
      >
        <DialogTitle className="sr-only">Message actions</DialogTitle>
        <div data-sheet-drag className="flex touch-none items-center gap-3 px-1">
          <UserAvatar userId={message.authorId} className="size-9" />
          <div className="min-w-0">
            <div className={cn("truncate font-bold", nameTintFor(message.authorId))}>{name}</div>
            <div className="text-muted-foreground truncate text-sm">{message.content || "attachment"}</div>
          </div>
        </div>
        <div className="flex justify-between" role="group" aria-label="React">
          {QUICK_EMOJI.map((emoji) => {
            const reaction = reactions.find((r) => r.emoji === emoji);
            return (
              <button
                key={emoji}
                type="button"
                aria-label={`React with ${emoji}`}
                aria-pressed={!!reaction?.me}
                disabled={full && !reaction}
                onClick={then(() => onReact(emoji, !reaction?.me))}
                className={cn(
                  tile,
                  "font-emoji text-2xl leading-none",
                  reaction?.me ? "bg-success-surface border-primary border-[1.5px]" : "bg-muted",
                )}
              >
                {emoji}
              </button>
            );
          })}
          <button
            type="button"
            aria-label="More emoji"
            disabled={full}
            onClick={then(onMoreEmoji)}
            className={cn(tile, "bg-input")}
          >
            <SmilePlus className="size-5.5" />
          </button>
        </div>
        <SheetMenu>
          <SheetMenuItem icon={<CornerUpLeft />} onClick={then(onReply)}>
            Reply
          </SheetMenuItem>
          {onViewReactions && (
            <SheetMenuItem icon={<Users />} onClick={then(onViewReactions)}>
              View reactions
            </SheetMenuItem>
          )}
          {onEdit && (
            <SheetMenuItem icon={<Pencil />} onClick={then(onEdit)}>
              Edit
            </SheetMenuItem>
          )}
        </SheetMenu>
        {onDelete && (
          <SheetMenu>
            <SheetMenuItem icon={<Trash2 />} destructive onClick={then(onDelete)}>
              Delete
            </SheetMenuItem>
          </SheetMenu>
        )}
      </DialogContent>
    </Dialog>
  );
}
