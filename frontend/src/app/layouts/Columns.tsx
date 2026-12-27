import type { ReactNode } from "react";
import { cn } from "@/shared/lib/utils";
import { ScrollArea } from "@/shared/ui/scroll-area";

/** Left column after the rail: a header, a scrolling list, and the signed-in user's panel at the bottom. */
export function Sidebar({ header, children, footer }: { header: ReactNode; children: ReactNode; footer?: ReactNode }) {
  return (
    <aside className="bg-surface-sidebar w-sidebar rounded-tl-shell mt-2 flex shrink-0 flex-col overflow-hidden max-md:mt-0 max-md:w-auto max-md:min-w-0 max-md:flex-1 max-md:rounded-none">
      <div className="h-header font-display border-secondary flex shrink-0 items-center border-b px-4 text-base font-bold max-md:text-[1.0625rem]">
        {header}
      </div>
      <ScrollArea className="min-h-0 flex-1">
        <div className="p-2 max-md:py-2.5">{children}</div>
      </ScrollArea>
      {footer && <div className="shrink-0">{footer}</div>}
    </aside>
  );
}

/** The page's main column: a header bar and a body that owns its own scrolling. */
export function MainColumn({ header, children }: { header: ReactNode; children: ReactNode }) {
  return (
    // without a sidebar it sits next to the rail and takes the rounded corner
    <main className="bg-surface-main [nav+&]:rounded-tl-shell mt-2 flex min-w-0 flex-1 flex-col max-md:mt-0">
      <header className="h-header font-display border-secondary flex shrink-0 items-center gap-3 border-b px-5 text-lg font-bold max-md:gap-1 max-md:px-1.5 max-md:text-[1.0625rem]">
        {header}
      </header>
      <div className="flex min-h-0 flex-1 flex-col">{children}</div>
    </main>
  );
}

/** Optional right column, e.g. the member list of a guild. */
export function RightColumn({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <aside className={cn("bg-surface-sidebar w-members mt-2 shrink-0", className)}>
      <ScrollArea className="h-full">
        {/* the scroller grows with its content, so the width is set here or long names would never truncate */}
        <div className="w-members px-3 py-4">{children}</div>
      </ScrollArea>
    </aside>
  );
}

/** Centered placeholder for panes that have nothing to show yet; `art` is a decorative illustration. */
export function EmptyState({ art, title, children }: { art?: ReactNode; title: string; children?: ReactNode }) {
  return (
    <div className="text-muted-foreground flex flex-1 flex-col items-center justify-center gap-4.5 p-8 text-center">
      {art && <div aria-hidden>{art}</div>}
      <h1 className="text-foreground text-[2.125rem] font-bold tracking-tight break-words max-md:text-[1.75rem]">
        {title}
      </h1>
      {children && <div className="text-ui flex max-w-sm flex-col items-center gap-4 leading-normal">{children}</div>}
    </div>
  );
}
