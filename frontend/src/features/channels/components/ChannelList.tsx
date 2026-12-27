import { Hash, Pencil, Plus, SlidersHorizontal } from "lucide-react";
import { useState } from "react";
import { NavLink } from "react-router";
import { paths } from "@/shared/paths";
import { type Channel, type Guild, useIsGuildOwner } from "@/features/guilds";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { CreateChannelDialog, EditChannelDialog } from "./ChannelDialog";

/**
 * The guild's channels in the sidebar; the owner can add channels and edit each one. `onOpenChannel` runs when one is
 * chosen or created, so that a drawer around the list can close.
 */
export function ChannelList({ guild, onOpenChannel }: { guild: Guild; onOpenChannel?: () => void }) {
  const guildId = guild.id ?? "";
  const isOwner = useIsGuildOwner(guild);
  const [creating, setCreating] = useState(false);
  const [editing, setEditing] = useState<Channel | null>(null);
  const channels = guild.channels ?? [];

  return (
    <>
      <div className="text-faint-foreground flex items-center pt-2 pr-1 pb-1.5 pl-2 text-[0.6875rem] font-bold tracking-[0.08em] uppercase max-md:h-11 max-md:py-0 max-md:pr-0 max-md:pl-2.5 max-md:text-xs">
        <span className="flex-1">Channels</span>
        {isOwner && (
          <Tooltip>
            <TooltipTrigger asChild>
              <Button
                size="icon-xs"
                className="max-md:text-label-foreground size-6.5 shadow-none max-md:size-11 max-md:rounded-xl max-md:bg-transparent max-md:[&_svg]:size-4.5!"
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
                onClick={onOpenChannel}
                className={({ isActive }) =>
                  cn(
                    "text-muted-foreground hover:bg-muted hover:text-foreground text-ui flex items-center gap-2 rounded-md px-2.5 py-2 max-md:h-11.5 max-md:gap-2.5 max-md:rounded-xl max-md:text-base max-md:font-medium",
                    isActive &&
                      "bg-secondary hover:bg-secondary [&>svg]:text-primary font-semibold text-white max-md:font-semibold",
                    isOwner && "pr-10 max-md:pr-12",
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
                  className="max-md:text-faint-foreground absolute top-1/2 right-1.5 -translate-y-1/2 opacity-0 group-hover:opacity-100 group-has-[[aria-current=page]]:opacity-100 focus-visible:opacity-100 max-md:right-0 max-md:size-11 max-md:rounded-xl max-md:opacity-100"
                  onClick={() => setEditing(channel)}
                >
                  <SlidersHorizontal className="max-md:hidden" />
                  <Pencil className="size-4 md:hidden" />
                </Button>
              )}
            </li>
          ) : null,
        )}
      </ul>
      {isOwner && (
        <>
          <CreateChannelDialog guildId={guildId} open={creating} onOpenChange={setCreating} onCreated={onOpenChannel} />
          {editing && <EditChannelDialog channel={editing} open onOpenChange={(open) => !open && setEditing(null)} />}
        </>
      )}
    </>
  );
}
