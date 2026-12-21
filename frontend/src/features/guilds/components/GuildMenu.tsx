import { ChevronDown, LogOut, SlidersHorizontal, UserPlus } from "lucide-react";
import { useState } from "react";
import { useNavigate } from "react-router";
import { paths } from "@/shared/paths";
import { toast } from "@/shared/lib/toast";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu";
import { type Guild, useLeaveGuild } from "../api";
import { guildErrorMessage } from "../lib";
import { useIsGuildOwner } from "../useIsGuildOwner";
import { GuildSettingsDialog } from "./GuildSettingsDialog";
import { InviteDialog } from "./InviteDialog";

/** The sidebar header: the guild's name opening its menu (invite and settings for the owner, leave for members). */
export function GuildMenu({ guild }: { guild: Guild }) {
  const isOwner = useIsGuildOwner(guild);
  const navigate = useNavigate();
  const [open, setOpen] = useState<"invite" | "settings" | "leave" | null>(null);
  const leave = useLeaveGuild(guild.id ?? "");
  const close = (next: boolean) => !next && setOpen(null);

  return (
    <>
      <DropdownMenu>
        <DropdownMenuTrigger className="hover:bg-secondary data-[state=open]:bg-secondary focus-visible:ring-ring/60 -mx-2 flex min-w-0 flex-1 cursor-pointer items-center gap-2 rounded-md p-2 text-left outline-none focus-visible:ring-[3px]">
          <span className="min-w-0 flex-1 truncate">{guild.name}</span>
          <ChevronDown className="text-muted-foreground size-4.5 shrink-0" aria-hidden />
        </DropdownMenuTrigger>
        <DropdownMenuContent align="start" className="w-58">
          {isOwner && (
            <>
              <DropdownMenuItem onSelect={() => setOpen("invite")}>
                <UserPlus /> Invite people
              </DropdownMenuItem>
              <DropdownMenuItem onSelect={() => setOpen("settings")}>
                <SlidersHorizontal /> Guild settings
              </DropdownMenuItem>
            </>
          )}
          {!isOwner && (
            <>
              {guild.description && (
                <>
                  <p className="text-muted-foreground px-2.5 py-2 text-xs leading-snug">{guild.description}</p>
                  <DropdownMenuSeparator />
                </>
              )}
              <DropdownMenuItem variant="destructive" onSelect={() => setOpen("leave")}>
                <LogOut /> Leave guild
              </DropdownMenuItem>
            </>
          )}
        </DropdownMenuContent>
      </DropdownMenu>

      {isOwner && (
        <>
          <InviteDialog guild={guild} open={open === "invite"} onOpenChange={close} />
          <GuildSettingsDialog guild={guild} open={open === "settings"} onOpenChange={close} />
        </>
      )}
      <ConfirmDialog
        open={open === "leave"}
        onOpenChange={close}
        title={`Leave ${guild.name}?`}
        description="You can only come back with a new invite."
        confirmLabel="Leave guild"
        icon={<LogOut />}
        tone="warning"
        pending={leave.isPending}
        error={leave.isError ? guildErrorMessage(leave.error) : undefined}
        onConfirm={() =>
          leave.mutate(undefined, {
            onSuccess: () => {
              toast.success(`You left ${guild.name}`);
              setOpen(null);
              navigate(paths.home, { replace: true });
            },
          })
        }
      />
    </>
  );
}
