import type { ReactNode } from "react";
import { Link } from "react-router";
import { cn } from "@/shared/lib/utils";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

/**
 * A round button of the server rail with a tooltip. `active` comes from the caller: NavLink's function className
 * would be stringified by the tooltip's Slot.
 */
export function RailItem({
  label,
  children,
  to,
  active = false,
  onClick,
}: {
  label: string;
  children: ReactNode;
  to?: string;
  active?: boolean;
  onClick?: () => void;
}) {
  const className = cn(
    "relative flex size-12 shrink-0 items-center justify-center overflow-hidden rounded-2xl bg-secondary text-foreground transition-all hover:rounded-xl hover:bg-primary hover:text-primary-foreground",
    active && "rounded-xl bg-primary text-primary-foreground",
  );
  return (
    <Tooltip>
      <TooltipTrigger asChild>
        {to ? (
          <Link to={to} aria-label={label} aria-current={active ? "page" : undefined} className={className}>
            {children}
          </Link>
        ) : (
          <button type="button" aria-label={label} onClick={onClick} className={className}>
            {children}
          </button>
        )}
      </TooltipTrigger>
      <TooltipContent side="right">{label}</TooltipContent>
    </Tooltip>
  );
}
