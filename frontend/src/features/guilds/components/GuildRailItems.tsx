import { useLocation } from "react-router";
import { paths } from "@/shared/paths";
import { RailItem } from "@/shared/ui/rail-item";
import { useGuilds } from "../api";
import { GuildIcon } from "./GuildIcon";

/** The user's guilds as round buttons for the rail; the open one is squared and highlighted. */
export function GuildRailItems() {
  const guilds = useGuilds().data ?? [];
  const { pathname } = useLocation();
  return (
    <>
      {guilds.map((guild) => {
        if (!guild.id) return null;
        const to = paths.guild(guild.id);
        const active = pathname === to || pathname.startsWith(`${to}/`);
        return (
          <RailItem key={guild.id} label={guild.name ?? "Guild"} to={to} active={active}>
            <GuildIcon guild={guild} />
          </RailItem>
        );
      })}
    </>
  );
}
