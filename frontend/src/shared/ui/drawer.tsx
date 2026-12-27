import { Dialog as DialogPrimitive } from "radix-ui";
import type { ReactNode } from "react";
import { useSwipe } from "@/shared/hooks/useSwipe";
import { cn } from "@/shared/lib/utils";
import { DialogOverlay } from "@/shared/ui/dialog";

const sides = {
  left: "left-0 data-[state=closed]:slide-out-to-left data-[state=open]:slide-in-from-left",
  right: "right-0 data-[state=closed]:slide-out-to-right data-[state=open]:slide-in-from-right",
};

/** A panel over the page from its left or right edge (phone layout). A swipe back or a tap beside it closes it. */
export function Drawer({
  side,
  title,
  open,
  onOpenChange,
  className,
  children,
}: {
  side: keyof typeof sides;
  /** Names the drawer for screen readers. */
  title: string;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  className?: string;
  children: ReactNode;
}) {
  const close = () => onOpenChange(false);
  const swipe = useSwipe(side === "left" ? { onLeft: close } : { onRight: close });
  return (
    <DialogPrimitive.Root open={open} onOpenChange={onOpenChange}>
      <DialogPrimitive.Portal>
        <DialogOverlay />
        <DialogPrimitive.Content
          aria-describedby={undefined}
          // focus the drawer, not its first button, which would show a focus ring after a tap
          onOpenAutoFocus={(e) => {
            e.preventDefault();
            (e.currentTarget as HTMLElement).focus();
          }}
          className={cn(
            "shadow-dialog data-[state=closed]:animate-out data-[state=open]:animate-in fixed inset-y-0 z-50 flex max-w-[calc(100%-3rem)] duration-200 outline-none",
            sides[side],
            className,
          )}
          {...swipe}
        >
          <DialogPrimitive.Title className="sr-only">{title}</DialogPrimitive.Title>
          {children}
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  );
}
