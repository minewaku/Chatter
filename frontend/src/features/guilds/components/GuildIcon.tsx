import { useState } from "react";
import { cn } from "@/shared/lib/utils";
import type { Guild } from "../api";
import { guildIconUrl, guildInitials } from "../lib";

/** The guild's icon, or its initials when it has none (or the image fails to load). */
export function GuildIcon({ guild, className }: { guild: Guild; className?: string }) {
  const url = guildIconUrl(guild);
  const [failed, setFailed] = useState<string | undefined>();
  if (url && failed !== url) {
    return <img src={url} alt="" className={cn("size-full object-cover", className)} onError={() => setFailed(url)} />;
  }
  return (
    <span className={cn("text-sm font-semibold", className)} aria-hidden>
      {guildInitials(guild.name)}
    </span>
  );
}
