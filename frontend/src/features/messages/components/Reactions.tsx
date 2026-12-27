import { SmilePlus } from "lucide-react";
import { Fragment, useState } from "react";
import { UserName } from "@/features/profile";
import { cn } from "@/shared/lib/utils";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { useReactionUsers } from "../api";
import type { Reaction } from "../cache";
import { EmojiPicker } from "./EmojiPicker";

/** The server refuses another new emoji on a message that already has this many. */
export const MAX_REACTIONS = 20;

/** One emoji and its count; lime when the viewer is among them. Clicking joins or leaves; hovering names people. */
function ReactionChip({
  channelId,
  messageId,
  reaction,
  onToggle,
}: {
  channelId: string;
  messageId: string;
  reaction: Reaction;
  onToggle: (emoji: string, add: boolean) => void;
}) {
  const { emoji = "", count = 0, me = false } = reaction;
  const [open, setOpen] = useState(false);
  const { data: users } = useReactionUsers(channelId, messageId, emoji, open);
  const others = users ? Math.max(0, count - users.length) : 0;
  return (
    <Tooltip open={open} onOpenChange={setOpen}>
      <TooltipTrigger asChild>
        <button
          type="button"
          aria-pressed={me}
          aria-label={`${emoji} ${count} ${count === 1 ? "reaction" : "reactions"}`}
          data-testid="reaction"
          onClick={() => onToggle(emoji, !me)}
          className={cn(
            "focus-visible:ring-ring/60 flex h-6 items-center gap-1.5 rounded-full border-[1.5px] px-2.5 text-[0.8125rem] font-semibold outline-none focus-visible:ring-[3px] max-md:h-8 max-md:px-2.75",
            me
              ? "bg-success-surface border-primary text-foreground"
              : "bg-muted border-input text-label-foreground hover:border-faint-foreground",
          )}
        >
          <span className="font-emoji text-ui leading-none max-md:text-base">{emoji}</span>
          {count}
        </button>
      </TooltipTrigger>
      <TooltipContent className="max-w-64" sideOffset={4}>
        {users?.length ? (
          <>
            {users.map((userId, i) => (
              <Fragment key={userId}>
                {i > 0 && (i === users.length - 1 && others === 0 ? " and " : ", ")}
                <UserName userId={userId} />
              </Fragment>
            ))}
            {others > 0 && ` and ${others} more`} reacted with <span className="font-emoji">{emoji}</span>
          </>
        ) : (
          emoji
        )}
      </TooltipContent>
    </Tooltip>
  );
}

/** The reactions under a message, in the order the server gives them, and a button to add another. */
export function Reactions({
  channelId,
  messageId,
  reactions,
  onToggle,
  onPick,
  onPicked,
}: {
  channelId: string;
  messageId: string;
  reactions: Reaction[];
  onToggle: (emoji: string, add: boolean) => void;
  onPick: (emoji: string) => void;
  onPicked: () => void;
}) {
  const [picking, setPicking] = useState(false);
  return (
    <div className="flex flex-wrap items-center gap-1.5 pt-1" role="group" aria-label="Reactions">
      {reactions.map((reaction) => (
        <ReactionChip
          key={reaction.emoji}
          channelId={channelId}
          messageId={messageId}
          reaction={reaction}
          onToggle={onToggle}
        />
      ))}
      {(reactions.length < MAX_REACTIONS || picking) && (
        <EmojiPicker
          label="Add another reaction"
          open={picking}
          onOpenChange={setPicking}
          onPick={onPick}
          onPicked={onPicked}
        >
          <button
            type="button"
            className="border-input text-faint-foreground hover:border-faint-foreground hover:text-foreground focus-visible:ring-ring/60 flex h-6 items-center rounded-full border-[1.5px] border-dashed px-2.5 outline-none focus-visible:ring-[3px] max-md:h-8 max-md:px-2.75"
          >
            <SmilePlus className="size-3.5 max-md:size-4" />
          </button>
        </EmojiPicker>
      )}
    </div>
  );
}
