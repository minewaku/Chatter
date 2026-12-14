import { useNavigate } from "react-router";
import { paths } from "@/shared/paths";
import type { Guild } from "./api";

/** Opens the guild's first channel (a new guild starts with #general). */
export function useOpenGuild(onDone?: () => void) {
  const navigate = useNavigate();
  return (guild: Guild) => {
    onDone?.();
    const first = guild.channels?.[0]?.id;
    if (guild.id) navigate(first ? paths.channel(guild.id, first) : paths.guild(guild.id));
  };
}
