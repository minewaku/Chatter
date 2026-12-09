import { Hash, Plus, Settings } from "lucide-react";
import { useState } from "react";
import { NavLink } from "react-router";
import { paths } from "@/app/paths";
import type { Channel, Guild } from "@/features/guilds";
import { useSession } from "@/shared/api/session";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { CreateChannelDialog, EditChannelDialog } from "./ChannelDialog";

/** The guild's channels in the sidebar; the owner can add channels and edit each one. */
export function ChannelList({ guild }: { guild: Guild }) {
  const guildId = guild.id ?? "";
  const me = useSession((s) => s.userId);
  const isOwner = !!me && guild.ownerId === me;
  const [creating, setCreating] = useState(false);
  const [editing, setEditing] = useState<Channel | null>(null);
  const channels = guild.channels ?? [];

  return (
    <>
      <div className="text-muted-foreground flex items-center px-2 pt-2 pb-1 text-xs font-semibold uppercase">
        <span className="flex-1">Channels</span>
        {isOwner && (
          <Tooltip>
            <TooltipTrigger asChild>
              <Button variant="ghost" size="icon-xs" aria-label="Create channel" onClick={() => setCreating(true)}>
                <Plus />
              </Button>
            </TooltipTrigger>
            <TooltipContent>Create channel</TooltipContent>
          </Tooltip>
        )}
      </div>
      {channels.length === 0 && <p className="text-muted-foreground px-2 py-1 text-sm">No channels yet.</p>}
      <ul className="grid gap-0.5" aria-label="Channels">
        {channels.map((channel) =>
          channel.id ? (
            <li key={channel.id} className="group relative">
              <NavLink
                to={paths.channel(guildId, channel.id)}
                className={({ isActive }) =>
                  cn(
                    "text-muted-foreground hover:bg-accent/60 hover:text-foreground flex items-center gap-1.5 rounded-md px-2 py-1.5 text-sm",
                    isActive && "bg-accent text-foreground",
                    isOwner && "pr-8",
                  )
                }
              >
                <Hash className="size-4 shrink-0" aria-hidden />
                <span className="truncate">{channel.name}</span>
              </NavLink>
              {isOwner && (
                <Button
                  variant="ghost"
                  size="icon-xs"
                  aria-label={`Edit channel ${channel.name}`}
                  className="absolute top-1/2 right-1 -translate-y-1/2 opacity-0 group-hover:opacity-100 focus-visible:opacity-100"
                  onClick={() => setEditing(channel)}
                >
                  <Settings />
                </Button>
              )}
            </li>
          ) : null,
        )}
      </ul>
      {isOwner && (
        <>
          <CreateChannelDialog guildId={guildId} open={creating} onOpenChange={setCreating} />
          {editing && <EditChannelDialog channel={editing} open onOpenChange={(open) => !open && setEditing(null)} />}
        </>
      )}
    </>
  );
}
