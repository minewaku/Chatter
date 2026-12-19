import { cn } from "@/shared/lib/utils";

/** The "C" of the logo, in the current text color. */
export function BrandMark({ className }: { className?: string }) {
  return (
    <svg
      className={className}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="3"
      strokeLinecap="round"
      aria-hidden="true"
    >
      <path d="M17 7.5A6.5 6.5 0 1 0 17 16.5" />
      <circle cx="18.5" cy="12" r="1.2" fill="currentColor" />
    </svg>
  );
}

/** The "C" mark on a tilted tile and the product name. `inverted` is for the lime panel. */
export function Brand({
  inverted = false,
  className,
  markClassName,
}: {
  inverted?: boolean;
  className?: string;
  /** Overrides the mark's color, e.g. to match a panel that is not lime. */
  markClassName?: string;
}) {
  return (
    <span className={cn("font-display flex items-center gap-3 text-2xl font-bold tracking-tight", className)}>
      <span
        className={cn(
          "flex size-11 -rotate-6 items-center justify-center rounded-xl",
          inverted ? "bg-ink text-primary" : "bg-primary text-ink",
          markClassName,
        )}
      >
        <BrandMark className="size-6" />
      </span>
      Chatter
    </span>
  );
}
