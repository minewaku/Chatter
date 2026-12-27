import { Slot } from "radix-ui";
import { lazy, type ReactElement, Suspense, useRef } from "react";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { Dialog, DialogContent, DialogTitle } from "@/shared/ui/dialog";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

// the emoji data is large: load it when a picker first opens
const EmojiGrid = lazy(() => import("./EmojiGrid"));

const loading = <p className="text-muted-foreground p-4 text-sm">Loading emoji…</p>;

/** The picker on a phone: a sheet at the bottom. The search waits for a tap, so the keyboard does not cover it. */
export function EmojiSheet({ onClose, onPick }: { onClose: () => void; onPick: (emoji: string) => void }) {
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent
        showCloseButton={false}
        aria-describedby={undefined}
        className="h-120 grid-cols-1 grid-rows-[minmax(0,1fr)] max-md:overflow-hidden max-md:pb-0"
        onCloseAutoFocus={(e) => e.preventDefault()}
      >
        <DialogTitle className="sr-only">Emoji picker</DialogTitle>
        <Suspense fallback={loading}>
          <EmojiGrid
            onPick={(emoji) => {
              onPick(emoji);
              onClose();
            }}
          />
        </Suspense>
      </DialogContent>
    </Dialog>
  );
}

/**
 * The emoji picker, opened by the button given as `children`. `onPicked` runs once it has closed after a choice and
 * decides where the keyboard goes; closing without a choice gives it back to the button.
 * On a phone it is a sheet.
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
  const phone = useIsPhone();
  if (phone)
    return (
      <>
        <Slot.Root aria-label={label} onClick={() => onOpenChange(true)}>
          {children}
        </Slot.Root>
        {open && <EmojiSheet onClose={() => onOpenChange(false)} onPick={onPick} />}
      </>
    );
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
        <Suspense fallback={loading}>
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
