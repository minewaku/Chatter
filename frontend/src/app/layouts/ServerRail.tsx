import { MessagesSquare, Plus } from "lucide-react";
import { useState } from "react";
import { useLocation } from "react-router";
import { paths } from "@/shared/paths";
import { AddGuildDialog, GuildRailItems } from "@/features/guilds";
import { RailItem } from "@/shared/ui/rail-item";
import { Separator } from "@/shared/ui/separator";

/** Home, then the user's guilds, then "add a guild" (create or join). */
export function ServerRail() {
  const [adding, setAdding] = useState(false);
  const { pathname } = useLocation();
  return (
    <nav
      aria-label="Guilds"
      className="bg-surface-rail w-rail flex shrink-0 flex-col items-center gap-2 overflow-y-auto py-3"
    >
      <RailItem label="Home" to={paths.home} active={pathname === paths.home}>
        <MessagesSquare className="size-6" aria-hidden />
      </RailItem>
      <Separator className="mx-auto w-8! shrink-0" />
      <GuildRailItems />
      <RailItem label="Add a guild" onClick={() => setAdding(true)}>
        <Plus className="size-6" aria-hidden />
      </RailItem>
      <AddGuildDialog open={adding} onOpenChange={setAdding} />
    </nav>
  );
}
