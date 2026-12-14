import type { ComponentProps, ReactNode } from "react";
import { cn } from "@/shared/lib/utils";

/** What the dialog and the alert dialog share: the header with its tilted icon tile, the title and the close button. */
export const dialogTitleClass = "text-[1.375rem] leading-tight font-bold tracking-tight";
export const dialogDescriptionClass = "text-sm leading-snug text-muted-foreground";
export const dialogCloseClass =
  "flex size-8.5 shrink-0 items-center justify-center rounded-md bg-muted text-label-foreground transition-colors outline-none hover:bg-accent hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/60 disabled:pointer-events-none disabled:opacity-50";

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
    <div className={cn("flex items-start gap-3.5 pr-11 text-left", className)} {...props}>
      {icon && (
        <span
          className={cn(
            "flex size-11 shrink-0 -rotate-6 items-center justify-center rounded-xl [&_svg]:size-5.5",
            tones[tone],
          )}
          aria-hidden
        >
          {icon}
        </span>
      )}
      <div className="flex min-w-0 flex-1 flex-col gap-1 break-words">{children}</div>
    </div>
  );
}
