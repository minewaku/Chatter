import type { ComponentProps, ReactNode } from "react";
import { cn } from "@/shared/lib/utils";

/** What the dialog and the alert dialog share: the header with its tilted icon tile, the title and the close button. */
export const dialogTitleClass = "text-[1.375rem] font-bold tracking-tight max-md:text-[1.3125rem] max-md:leading-[1.2]";
export const dialogDescriptionClass = "text-sm leading-snug text-muted-foreground";
export const dialogCloseClass =
  "flex size-8.5 shrink-0 items-center justify-center rounded-md bg-muted text-label-foreground transition-colors outline-none hover:bg-accent hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/60 disabled:pointer-events-none disabled:opacity-50 max-md:size-11 max-md:rounded-xl";

/**
 * On a phone a dialog is a sheet at the bottom edge: full width, closed by dragging it down as well. Everything here
 * is behind `max-md:` and goes after the desktop classes.
 */
export const phoneSheetClass =
  "max-md:shadow-sheet max-md:rounded-t-dialog max-md:top-auto max-md:bottom-0 max-md:left-0 max-md:max-h-[calc(100dvh-3rem)] max-md:max-w-none max-md:translate-x-0 max-md:translate-y-0 max-md:gap-4.5 max-md:rounded-b-none max-md:border-0 max-md:border-t max-md:px-5 max-md:pt-8 max-md:pb-7 max-md:data-[state=closed]:fade-out-100 max-md:data-[state=closed]:slide-out-to-bottom max-md:data-[state=closed]:zoom-out-100 max-md:data-[state=open]:fade-in-100 max-md:data-[state=open]:slide-in-from-bottom max-md:data-[state=open]:zoom-in-100";

/** The save button of a full-screen dialog's tab stays at the bottom edge while the form scrolls; desktop is untouched. */
export const phoneSaveBarClass =
  "max-md:bg-card max-md:border-secondary max-md:sticky max-md:bottom-0 max-md:z-10 max-md:-mx-4 max-md:mt-auto max-md:border-t max-md:px-4 max-md:pt-3 max-md:pb-6";

/** The bar at the top of a phone sheet; the whole strip can be dragged. */
export function SheetHandle({ className }: { className?: string }) {
  return (
    <span
      data-sheet-drag
      aria-hidden
      className="absolute inset-x-0 top-0 z-10 flex h-7 touch-none justify-center pt-2.5 md:hidden"
    >
      <span className={cn("bg-outline-strong h-1 w-10 rounded-full", className)} />
    </span>
  );
}

const tones = {
  primary: "bg-primary text-ink",
  info: "bg-info text-ink",
  violet: "bg-violet text-white",
  warning: "bg-warning text-ink",
  destructive: "bg-destructive text-ink",
  owner: "bg-owner text-ink",
};

export type DialogTone = keyof typeof tones;

export function DialogHeading({
  icon,
  tone = "primary",
  className,
  children,
  ...props
}: ComponentProps<"div"> & { icon?: ReactNode; tone?: DialogTone }) {
  return (
    // the right padding leaves room for the close button
    <div
      data-sheet-drag
      className={cn(
        "flex items-start gap-3.5 pr-11 text-left max-md:touch-none max-md:pr-14",
        // on a full screen the back button takes the icon's place
        "max-md:group-data-[phone=screen]/dialog:min-h-15 max-md:group-data-[phone=screen]/dialog:items-center max-md:group-data-[phone=screen]/dialog:pr-2 max-md:group-data-[phone=screen]/dialog:pl-13.5",
        className,
      )}
      {...props}
    >
      {icon && (
        <span
          className={cn(
            "flex size-11 shrink-0 -rotate-6 items-center justify-center rounded-xl max-md:group-data-[phone=screen]/dialog:hidden [&_svg]:size-5.5",
            tones[tone],
          )}
          aria-hidden
        >
          {icon}
        </span>
      )}
      <div className="flex min-w-0 flex-1 flex-col gap-1 break-words max-md:group-data-[phone=screen]/dialog:gap-px">
        {children}
      </div>
    </div>
  );
}
