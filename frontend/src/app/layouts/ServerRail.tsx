import { paths } from "@/app/paths";
import { MessagesSquare, Plus } from "lucide-react";
import { NavLink } from "react-router";
import { cn } from "@/shared/lib/utils";
import { Separator } from "@/shared/ui/separator";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

function RailButton({
  label,
  children,
  to,
  onClick,
}: {
  label: string;
  children: React.ReactNode;
  to?: string;
  onClick?: () => void;
}) {
  const className = (active: boolean) =>
    cn(
      "flex size-12 items-center justify-center rounded-2xl bg-secondary text-foreground transition-all hover:rounded-xl hover:bg-primary hover:text-primary-foreground",
      active && "rounded-xl bg-primary text-primary-foreground",
    );
  return (
    <Tooltip>
      <TooltipTrigger asChild>
        {to ? (
          <NavLink to={to} aria-label={label} className={({ isActive }) => className(isActive)}>
            {children}
          </NavLink>
        ) : (
          <button type="button" aria-label={label} onClick={onClick} className={className(false)}>
            {children}
          </button>
        )}
      </TooltipTrigger>
      <TooltipContent side="right">{label}</TooltipContent>
    </Tooltip>
  );
}

/** Home, then the user's guilds (Phase 3), then "create a guild". */
export function ServerRail() {
  return (
    <nav aria-label="Guilds" className="bg-surface-rail w-rail flex shrink-0 flex-col items-center gap-2 py-3">
      <RailButton label="Home" to={paths.home}>
        <MessagesSquare className="size-6" aria-hidden />
      </RailButton>
      <Separator className="mx-auto w-8!" />
      <RailButton label="Create a guild">
        <Plus className="size-6" aria-hidden />
      </RailButton>
    </nav>
  );
}
