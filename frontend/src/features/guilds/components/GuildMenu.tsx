import { ChevronDown, LogOut, Settings, UserPlus } from "lucide-react";
import { useState } from "react";
import { useNavigate } from "react-router";
import { paths } from "@/app/paths";
import { useSession } from "@/shared/api/session";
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
import { GuildSettingsDialog } from "./GuildSettingsDialog";
import { InviteDialog } from "./InviteDialog";

/** The sidebar header: the guild's name opening its menu (invite and settings for the owner, leave for members). */
export function GuildMenu({ guild }: { guild: Guild }) {
  const me = useSession((s) => s.userId);
  const isOwner = !!me && guild.ownerId === me;
  const navigate = useNavigate();
  const [open, setOpen] = useState<"invite" | "settings" | "leave" | null>(null);
  const leave = useLeaveGuild(guild.id ?? "");
  const close = (next: boolean) => !next && setOpen(null);

  return (
    <>
      <DropdownMenu>
        <DropdownMenuTrigger className="hover:bg-accent/60 -mx-2 flex min-w-0 flex-1 items-center gap-2 rounded-md px-2 py-1 text-left outline-none">
          <span className="min-w-0 flex-1 truncate">{guild.name}</span>
          <ChevronDown className="size-4 shrink-0" aria-hidden />
        </DropdownMenuTrigger>
        <DropdownMenuContent align="start" className="w-56">
          {isOwner && (
            <>
              <DropdownMenuItem onSelect={() => setOpen("invite")}>
                <UserPlus /> Invite people
              </DropdownMenuItem>
              <DropdownMenuItem onSelect={() => setOpen("settings")}>
                <Settings /> Guild settings
              </DropdownMenuItem>
            </>
          )}
          {!isOwner && (
            <>
              {guild.description && (
                <>
                  <p className="text-muted-foreground px-2 py-1.5 text-xs">{guild.description}</p>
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
        pending={leave.isPending}
        error={leave.isError ? guildErrorMessage(leave.error) : undefined}
        onConfirm={() =>
          leave.mutate(undefined, {
            onSuccess: () => {
              setOpen(null);
              navigate(paths.home, { replace: true });
            },
          })
        }
      />
    </>
  );
}
