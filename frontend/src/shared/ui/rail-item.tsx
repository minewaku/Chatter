import type { ReactNode } from "react";
import { Link } from "react-router";
import { cn } from "@/shared/lib/utils";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

const variants = {
  home: { idle: "bg-primary text-ink -rotate-6 hover:brightness-110", active: "bg-primary text-ink -rotate-6" },
  guild: { idle: "hover:brightness-110", active: "border-2 border-primary" },
  add: { idle: "border-outline-strong border-2 border-dashed text-primary hover:border-primary", active: "" },
};

/**
 * A squircle button of the server rail with a tooltip and, when active, a bar at the rail's edge. `active` comes from
 * the caller: NavLink's function className would be stringified by the tooltip's Slot.
 */
export function RailItem({
  label,
  children,
  to,
  active = false,
  variant = "guild",
  onClick,
}: {
  label: string;
  children: ReactNode;
  to?: string;
  active?: boolean;
  variant?: keyof typeof variants;
  onClick?: () => void;
}) {
  const className = cn(
    "flex size-12 shrink-0 items-center justify-center overflow-hidden rounded-2xl transition-all outline-none focus-visible:ring-[3px] focus-visible:ring-ring/60",
    active ? variants[variant].active : variants[variant].idle,
  );
  return (
    <div className="relative flex shrink-0 items-center">
      {active && <span className="bg-primary absolute -left-3.5 h-9 w-[5px] rounded-r-sm max-md:-left-3" aria-hidden />}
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
    </div>
  );
}
