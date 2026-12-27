import { Plus } from "lucide-react";
import { useState } from "react";
import { useLocation } from "react-router";
import { paths } from "@/shared/paths";
import { AddGuildDialog, GuildRailItems } from "@/features/guilds";
import { BrandMark } from "@/shared/ui/brand";
import { RailItem } from "@/shared/ui/rail-item";
import { Separator } from "@/shared/ui/separator";

/** Home, then the user's guilds, then "add a guild" (create or join). */
export function ServerRail() {
  const [adding, setAdding] = useState(false);
  const { pathname } = useLocation();
  return (
    <nav
      aria-label="Guilds"
      className="bg-surface-rail w-rail flex shrink-0 flex-col items-center gap-2.5 overflow-y-auto py-3.5 max-md:w-18 max-md:py-3"
    >
      <RailItem label="Home" variant="home" to={paths.home} active={pathname === paths.home}>
        <BrandMark className="size-6.5" />
      </RailItem>
      <Separator className="mx-auto h-0.5! w-8! shrink-0 rounded-full" />
      <GuildRailItems />
      <RailItem label="Add a guild" variant="add" onClick={() => setAdding(true)}>
        <Plus className="size-5" strokeWidth={2.4} aria-hidden />
      </RailItem>
      <AddGuildDialog open={adding} onOpenChange={setAdding} />
    </nav>
  );
}
