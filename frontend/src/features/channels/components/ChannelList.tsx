import { Hash, Plus, SlidersHorizontal } from "lucide-react";
import { useState } from "react";
import { NavLink } from "react-router";
import { paths } from "@/shared/paths";
import { type Channel, type Guild, useIsGuildOwner } from "@/features/guilds";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { CreateChannelDialog, EditChannelDialog } from "./ChannelDialog";

/** The guild's channels in the sidebar; the owner can add channels and edit each one. */
export function ChannelList({ guild }: { guild: Guild }) {
  const guildId = guild.id ?? "";
  const isOwner = useIsGuildOwner(guild);
  const [creating, setCreating] = useState(false);
  const [editing, setEditing] = useState<Channel | null>(null);
  const channels = guild.channels ?? [];

  return (
    <>
      <div className="text-faint-foreground flex items-center pt-2 pr-1 pb-1.5 pl-2 text-[0.6875rem] font-bold tracking-[0.08em] uppercase">
        <span className="flex-1">Channels</span>
        {isOwner && (
          <Tooltip>
            <TooltipTrigger asChild>
              <Button
                size="icon-xs"
                className="size-6.5 shadow-none"
                aria-label="Create channel"
                onClick={() => setCreating(true)}
              >
                <Plus strokeWidth={3} />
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
                    "text-muted-foreground hover:bg-muted hover:text-foreground text-ui flex items-center gap-2 rounded-md px-2.5 py-2",
                    isActive && "bg-secondary hover:bg-secondary [&>svg]:text-primary font-semibold text-white",
                    isOwner && "pr-10",
                  )
                }
              >
                <Hash className="size-4.5 shrink-0" aria-hidden />
                <span className="truncate">{channel.name}</span>
              </NavLink>
              {isOwner && (
                <Button
                  variant="ghost"
                  size="icon-xs"
                  aria-label={`Edit channel ${channel.name}`}
                  className="absolute top-1/2 right-1.5 -translate-y-1/2 opacity-0 group-hover:opacity-100 group-has-[[aria-current=page]]:opacity-100 focus-visible:opacity-100"
                  onClick={() => setEditing(channel)}
                >
                  <SlidersHorizontal />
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
