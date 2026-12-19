import { lazy, type ReactElement, Suspense, useRef } from "react";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

// the emoji data is large: load it when a picker first opens
const EmojiGrid = lazy(() => import("./EmojiGrid"));

/**
 * The emoji picker, opened by the button given as `children`. `onPicked` runs once it has closed after a choice and
 * decides where the keyboard goes; closing without a choice gives it back to the button.
 */
export function EmojiPicker({
  label,
  open,
  onOpenChange,
  onPick,
  onPicked,
  children,
}: {
  label: string;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onPick: (emoji: string) => void;
  onPicked: () => void;
  children: ReactElement;
}) {
  const picked = useRef(false);
  return (
    <Popover open={open} onOpenChange={onOpenChange}>
      <Tooltip>
        <TooltipTrigger asChild>
          <PopoverTrigger asChild aria-label={label}>
            {children}
          </PopoverTrigger>
        </TooltipTrigger>
        <TooltipContent>{label}</TooltipContent>
      </Tooltip>
      <PopoverContent
        align="end"
        collisionPadding={12}
        aria-label="Emoji picker"
        className="h-96 w-90"
        onCloseAutoFocus={(e) => {
          if (!picked.current) return;
          picked.current = false;
          e.preventDefault();
          onPicked();
        }}
      >
        <Suspense fallback={<p className="text-muted-foreground p-4 text-sm">Loading emoji…</p>}>
          <EmojiGrid
            onPick={(emoji) => {
              picked.current = true;
              onPick(emoji);
              onOpenChange(false);
            }}
          />
        </Suspense>
      </PopoverContent>
    </Popover>
  );
}
