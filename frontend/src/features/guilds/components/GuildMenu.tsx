import { ChevronDown, LogOut, SlidersHorizontal, UserPlus } from "lucide-react";
import { useState } from "react";
import { useNavigate } from "react-router";
import { paths } from "@/shared/paths";
import { toast } from "@/shared/lib/toast";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Dialog, DialogContent, DialogTitle } from "@/shared/ui/dialog";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu";
import { SheetMenu, SheetMenuItem } from "@/shared/ui/sheet-menu";
import { type Guild, useLeaveGuild } from "../api";
import { guildErrorMessage } from "../lib";
import { useIsGuildOwner } from "../useIsGuildOwner";
import { GuildIcon } from "./GuildIcon";
import { GuildSettingsDialog } from "./GuildSettingsDialog";
import { InviteDialog } from "./InviteDialog";

const triggerClass =
  "hover:bg-secondary data-[state=open]:bg-secondary focus-visible:ring-ring/60 -mx-2 flex min-w-0 flex-1 cursor-pointer items-center gap-2 rounded-md p-2 text-left outline-none focus-visible:ring-[3px]";

/** The menu on a phone: a sheet with the guild on top. */
function GuildMenuSheet({
  guild,
  isOwner,
  onClose,
  onChoose,
}: {
  guild: Guild;
  isOwner: boolean;
  onClose: () => void;
  onChoose: (dialog: "invite" | "settings" | "leave") => void;
}) {
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent showCloseButton={false} aria-describedby={undefined} className="grid-cols-1">
        <div data-sheet-drag className="flex touch-none items-center gap-3.5 px-1">
          <span className="size-12 shrink-0 overflow-hidden rounded-2xl">
            <GuildIcon guild={guild} />
          </span>
          <div className="min-w-0 flex-1">
            <DialogTitle className="text-xl font-bold wrap-anywhere">{guild.name}</DialogTitle>
            {guild.description && (
              <p className="text-muted-foreground mt-0.5 line-clamp-4 text-sm leading-snug wrap-anywhere">
                {guild.description}
              </p>
            )}
          </div>
        </div>
        <SheetMenu>
          {isOwner ? (
            <>
              <SheetMenuItem icon={<UserPlus />} onClick={() => onChoose("invite")}>
                Invite people
              </SheetMenuItem>
              <SheetMenuItem icon={<SlidersHorizontal />} onClick={() => onChoose("settings")}>
                Guild settings
              </SheetMenuItem>
            </>
          ) : (
            <SheetMenuItem icon={<LogOut />} destructive onClick={() => onChoose("leave")}>
              Leave guild
            </SheetMenuItem>
          )}
        </SheetMenu>
      </DialogContent>
    </Dialog>
  );
}

/** The sidebar header: the guild's name opening its menu (invite and settings for the owner, leave for members). */
export function GuildMenu({ guild }: { guild: Guild }) {
  const isOwner = useIsGuildOwner(guild);
  const navigate = useNavigate();
  const phone = useIsPhone();
  const [open, setOpen] = useState<"menu" | "invite" | "settings" | "leave" | null>(null);
  const leave = useLeaveGuild(guild.id ?? "");
  const close = (next: boolean) => !next && setOpen(null);

  const label = (
    <>
      <span className="min-w-0 flex-1 truncate">{guild.name}</span>
      <ChevronDown className="text-muted-foreground size-4.5 shrink-0" aria-hidden />
    </>
  );

  return (
    <>
      {phone ? (
        <>
          <button
            type="button"
            aria-haspopup="dialog"
            className={`${triggerClass} h-11`}
            onClick={() => setOpen("menu")}
          >
            {label}
          </button>
          {open === "menu" && (
            <GuildMenuSheet guild={guild} isOwner={isOwner} onClose={() => setOpen(null)} onChoose={setOpen} />
          )}
        </>
      ) : (
        <DropdownMenu>
          <DropdownMenuTrigger className={triggerClass}>{label}</DropdownMenuTrigger>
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
      )}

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
