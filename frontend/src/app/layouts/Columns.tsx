import type { ReactNode } from "react";
import { cn } from "@/shared/lib/utils";
import { ScrollArea } from "@/shared/ui/scroll-area";

/** Left column after the rail: a header, a scrolling list, and the signed-in user's panel at the bottom. */
export function Sidebar({ header, children, footer }: { header: ReactNode; children: ReactNode; footer?: ReactNode }) {
  return (
    <aside className="bg-surface-sidebar w-sidebar flex shrink-0 flex-col">
      <div className="h-header flex shrink-0 items-center border-b px-4 font-semibold">{header}</div>
      <ScrollArea className="min-h-0 flex-1">
        <div className="p-2">{children}</div>
      </ScrollArea>
      {footer && <div className="shrink-0 border-t p-2">{footer}</div>}
    </aside>
  );
}

/** The page's main column: a header bar and a body that owns its own scrolling. */
export function MainColumn({ header, children }: { header: ReactNode; children: ReactNode }) {
  return (
    <main className="bg-surface-main flex min-w-0 flex-1 flex-col">
      <header className="h-header flex shrink-0 items-center gap-2 border-b px-4">{header}</header>
      <div className="flex min-h-0 flex-1 flex-col">{children}</div>
    </main>
  );
}

/** Optional right column, e.g. the member list of a guild. */
export function RightColumn({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <aside className={cn("bg-surface-sidebar w-members shrink-0", className)}>
      <ScrollArea className="h-full">
        <div className="p-3">{children}</div>
      </ScrollArea>
    </aside>
  );
}

/** Centered placeholder for lists and panes that have nothing to show yet. */
export function EmptyState({ icon, title, children }: { icon?: ReactNode; title: string; children?: ReactNode }) {
  return (
    <div className="text-muted-foreground flex flex-1 flex-col items-center justify-center gap-2 p-8 text-center">
      {icon}
      <p className="text-foreground font-medium">{title}</p>
      {children && <p className="max-w-sm text-sm">{children}</p>}
    </div>
  );
}
