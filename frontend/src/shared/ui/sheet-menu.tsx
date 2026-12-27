import type { ComponentProps, ReactNode } from "react";
import { cn } from "@/shared/lib/utils";

/** A group of actions in a phone's bottom sheet, in place of a dropdown menu or a hover toolbar. */
export function SheetMenu({ children }: { children: ReactNode }) {
  return <div className="bg-muted flex flex-col overflow-hidden rounded-2xl">{children}</div>;
}

export function SheetMenuItem({
  icon,
  destructive = false,
  className,
  children,
  ...props
}: ComponentProps<"button"> & { icon: ReactNode; destructive?: boolean }) {
  return (
    <button
      type="button"
      className={cn(
        "group/item active:bg-accent focus-visible:bg-accent flex items-center gap-3.5 pl-3.5 text-left text-base font-semibold outline-none [&>svg]:size-5 [&>svg]:shrink-0",
        destructive && "text-pink-soft",
        className,
      )}
      {...props}
    >
      {icon}
      {/* the line between two items starts at the text */}
      <span className="border-input flex min-h-13 flex-1 items-center pr-3.5 group-not-first/item:border-t">
        {children}
      </span>
    </button>
  );
}
