import { Branch as DismissableLayerBranch } from "@radix-ui/react-dismissable-layer";
import { Check, CircleAlert, Crown, Info, LoaderCircle, TriangleAlert, XIcon } from "lucide-react";
import type { ReactNode } from "react";
import { createPortal } from "react-dom";
import { cn } from "@/shared/lib/utils";
import { type Toast, type ToastKind, toast as toasts, useToasts } from "@/shared/lib/toast";
import { Button } from "@/shared/ui/button";

const looks: Record<ToastKind, { tile: string; bar?: string; title?: string; icon: ReactNode }> = {
  success: { tile: "bg-primary text-ink", bar: "bg-primary", icon: <Check /> },
  info: { tile: "bg-info text-ink", bar: "bg-info", icon: <Info /> },
  owner: { tile: "bg-owner text-ink", bar: "bg-owner", icon: <Crown /> },
  error: { tile: "bg-destructive text-ink", title: "text-pink-soft", icon: <CircleAlert /> },
  warning: { tile: "bg-warning text-ink", title: "text-warning-soft", icon: <TriangleAlert /> },
  pending: { tile: "bg-violet text-white", icon: <LoaderCircle className="animate-spin motion-reduce:animate-none" /> },
};

/**
 * The toasts, bottom right above everything, dialogs included; on a phone at the top, under the header. As a dismissable-layer branch, a click or focus here is
 * not "outside" an open dialog or menu, so closing a toast leaves them open. (Radix decides at the click, when the
 * closed toast is already gone from the page, so a DOM check could not tell.)
 */
export function Toaster() {
  const list = useToasts((s) => s.toasts);
  return createPortal(
    <DismissableLayerBranch asChild>
      <section
        aria-label="Notifications"
        aria-live="polite"
        data-testid="toaster"
        className="pointer-events-auto fixed right-6 bottom-6 z-100 max-md:inset-x-2.5 max-md:top-16.5 max-md:bottom-auto"
      >
        <ol className="flex w-95 flex-col gap-2.5 max-md:w-auto max-md:gap-2">
          {list.map((t) => (
            <ToastItem key={t.key} toast={t} />
          ))}
        </ol>
      </section>
    </DismissableLayerBranch>,
    document.body,
  );
}

function ToastItem({ toast }: { toast: Toast }) {
  const look = looks[toast.kind];
  const timed = Number.isFinite(toast.duration);
  const close = () => toasts.dismiss(toast.id);
  return (
    <li
      role={toast.kind === "error" ? "alert" : undefined}
      data-kind={toast.kind}
      className={cn(
        "group bg-muted shadow-popover animate-in fade-in-0 slide-in-from-bottom-4 max-md:slide-in-from-top-4 relative flex items-start gap-3 overflow-hidden rounded-2xl border py-3.5 pr-3 pl-3.5 duration-200 motion-reduce:animate-none max-md:py-3 max-md:pr-1 max-md:pl-3",
        toast.kind === "error" ? "border-destructive-border" : "border-input",
        timed && "pb-4 max-md:pb-3.5",
      )}
    >
      <span
        aria-hidden
        className={cn(
          "flex size-9 shrink-0 -rotate-6 items-center justify-center rounded-xl [&_svg]:size-4.5 [&_svg]:stroke-3",
          look.tile,
        )}
      >
        {look.icon}
      </span>
      <div className="flex min-w-0 flex-1 flex-col gap-0.75 pt-px break-words">
        <p className={cn("text-[0.90625rem] font-bold", look.title)}>{toast.title}</p>
        {toast.description && (
          <p className="text-muted-foreground text-[0.8125rem] leading-snug max-md:text-sm">{toast.description}</p>
        )}
        {toast.action && (
          <div className="mt-2 flex">
            <Button
              type="button"
              size="sm"
              variant={toast.kind === "error" ? "destructive" : "default"}
              className="h-8 shadow-none max-md:h-11 max-md:rounded-lg max-md:px-4 max-md:font-bold"
              onClick={() => {
                toast.action?.onClick();
                close();
              }}
            >
              {toast.action.label}
            </Button>
          </div>
        )}
      </div>
      {toast.kind !== "pending" && (
        <button
          type="button"
          aria-label="Dismiss"
          onClick={close}
          className="text-faint-foreground hover:bg-accent hover:text-foreground focus-visible:ring-ring/60 flex size-8 shrink-0 items-center justify-center rounded-md outline-none focus-visible:ring-[3px] max-md:size-11 max-md:rounded-xl"
        >
          <XIcon className="size-3.5 max-md:size-4" />
        </button>
      )}
      {timed && (
        <>
          <span aria-hidden className="bg-border absolute inset-x-0 bottom-0 h-0.75" />
          {/* The bar is the timer: when its animation ends the toast goes. Hover or focus pauses it. */}
          <span
            aria-hidden
            className={cn(
              "animate-toast-timer absolute inset-x-0 bottom-0 h-0.75 origin-left group-focus-within:[animation-play-state:paused] group-hover:[animation-play-state:paused]",
              look.bar,
            )}
            style={{ animationDuration: `${toast.duration}ms` }}
            onAnimationEnd={close}
          />
        </>
      )}
    </li>
  );
}
