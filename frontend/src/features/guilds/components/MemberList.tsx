import { CircleAlert, Crown, MoreHorizontal } from "lucide-react";
import { useState } from "react";
import { ProfileAvatar, displayNameOf, useProfile } from "@/features/profile";
import { useGuildPresence, useOnlineMap } from "@/features/realtime";
import { useSession } from "@/shared/api/session";
import { useSeen } from "@/shared/hooks/useSeen";
import { nameTintFor } from "@/shared/lib/tint";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu";
import { Label } from "@/shared/ui/label";
import { Textarea } from "@/shared/ui/textarea";
import { type Guild, type Member, useBanMember, useKickMember, useMembers, useTransferOwnership } from "../api";
import { guildErrorMessage } from "../lib";
import { useIsGuildOwner } from "../useIsGuildOwner";

type Action = { kind: "kick" | "ban" | "transfer"; userId: string; name: string };

function MemberRow({
  member,
  online,
  canManage,
  onAction,
}: {
  member: Member;
  online: boolean;
  canManage: boolean;
  onAction: (action: Action) => void;
}) {
  const userId = member.userId ?? "";
  // The profile is read only once the row nears the visible part of the list; rows seen together share one request.
  const [ref, seen] = useSeen<HTMLLIElement>();
  const profile = useProfile(userId, { enabled: seen });
  const name = displayNameOf(profile.data, userId);
  const loading = !profile.data && !profile.isError;
  const act = (kind: Action["kind"]) => () => onAction({ kind, userId, name });
  return (
    <li
      ref={ref}
      className="group hover:bg-muted flex items-center gap-2.5 rounded-md px-2 py-1.5"
      data-testid="member-row"
    >
      <span className={cn("relative shrink-0", !online && "opacity-45 grayscale")}>
        <ProfileAvatar name={loading ? "" : name} avatarUrl={profile.data?.avatarUrl} seed={userId} />
        {online && (
          <span
            className="bg-online border-surface-sidebar absolute -right-[3px] -bottom-[3px] box-content size-2.5 rounded-full border-[3px]"
            aria-label="Online"
            role="img"
          />
        )}
      </span>
      {loading ? (
        <span className="min-w-0 flex-1" aria-busy="true" aria-label="Loading member">
          <span className="bg-input block h-3 w-24 animate-pulse rounded-sm" />
        </span>
      ) : (
        <span
          className={cn(
            "text-ui min-w-0 flex-1 truncate font-semibold",
            online ? nameTintFor(userId) : "text-faint-foreground font-normal",
          )}
        >
          {name}
        </span>
      )}
      {member.owner && <Crown className="text-owner size-4.5 fill-current" role="img" aria-label="Owner" />}
      {canManage && !member.owner && (
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button
              variant="ghost"
              size="icon-xs"
              aria-label={`Manage ${name}`}
              className="bg-input text-foreground opacity-0 group-hover:opacity-100 focus-visible:opacity-100 data-[state=open]:opacity-100"
            >
              <MoreHorizontal />
            </Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end">
            <DropdownMenuItem onSelect={act("transfer")}>Transfer ownership</DropdownMenuItem>
            <DropdownMenuSeparator />
            <DropdownMenuItem variant="destructive" onSelect={act("kick")}>
              Kick
            </DropdownMenuItem>
            <DropdownMenuItem variant="destructive" onSelect={act("ban")}>
              Ban
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      )}
    </li>
  );
}

/** The guild's members, owner first; the owner can kick, ban or hand over ownership from each row. */
export function MemberList({ guild }: { guild: Guild }) {
  const guildId = guild.id ?? "";
  const isOwner = useIsGuildOwner(guild);
  const members = useMembers(guildId);
  const [action, setAction] = useState<Action | null>(null);
  const [reason, setReason] = useState("");
  const kick = useKickMember(guildId);
  const ban = useBanMember(guildId);
  const transfer = useTransferOwnership(guildId);
  const mutation = action?.kind === "kick" ? kick : action?.kind === "ban" ? ban : transfer;

  useGuildPresence(guildId);
  const onlineMap = useOnlineMap();
  const self = useSession((s) => s.userId);
  const isOnline = (m: Member) => !!m.userId && (onlineMap[m.userId] === true || m.userId === self);
  const list = members.data ?? [];
  const groups = [
    { label: "Owner", members: list.filter((m) => m.owner) },
    { label: "Online", members: list.filter((m) => !m.owner && isOnline(m)) },
    { label: "Offline", members: list.filter((m) => !m.owner && !isOnline(m)) },
  ].filter((group) => group.members.length > 0);
  const close = () => {
    setAction(null);
    setReason("");
    kick.reset();
    ban.reset();
    transfer.reset();
  };
  const confirm = () => {
    if (!action) return;
    const options = { onSuccess: close };
    if (action.kind === "kick") kick.mutate(action.userId, options);
    else if (action.kind === "ban") ban.mutate({ userId: action.userId, reason: reason.trim() }, options);
    else transfer.mutate(action.userId, options);
  };

  const copy = {
    kick: { title: `Kick ${action?.name}?`, text: "They can join again with an invite.", label: "Kick" },
    ban: {
      title: `Ban ${action?.name}?`,
      text: "They are removed and cannot join again until the ban is lifted.",
      label: "Ban",
    },
    transfer: {
      title: "Transfer ownership?",
      text: `${action?.name} becomes the owner. You stay a member but lose the owner rights.`,
      label: "Transfer ownership",
    },
  }[action?.kind ?? "kick"];

  return (
    <>
      {members.isError ? (
        <p className="text-muted-foreground px-2 text-sm">Could not load the members.</p>
      ) : (
        <div className="flex flex-col gap-3.5" aria-label="Members" role="group">
          {groups.map((group) => (
            <section key={group.label} className="flex flex-col gap-1">
              <h3 className="text-faint-foreground px-2 pt-1 pb-1.5 font-sans text-[0.6875rem] font-bold tracking-[0.08em] uppercase">
                {group.label} — {group.members.length}
              </h3>
              <ul className="grid gap-1" aria-label={group.label}>
                {group.members.map((member) => (
                  <MemberRow
                    key={member.userId}
                    member={member}
                    online={isOnline(member)}
                    canManage={isOwner}
                    onAction={setAction}
                  />
                ))}
              </ul>
            </section>
          ))}
        </div>
      )}
      <ConfirmDialog
        open={!!action}
        onOpenChange={(open) => !open && close()}
        title={copy.title}
        description={copy.text}
        confirmLabel={copy.label}
        icon={action?.kind === "transfer" ? <Crown /> : <CircleAlert />}
        tone={action?.kind === "transfer" ? "owner" : "destructive"}
        pending={mutation.isPending}
        error={mutation.isError ? guildErrorMessage(mutation.error) : undefined}
        onConfirm={confirm}
      >
        {action?.kind === "ban" && (
          <div className="grid gap-2">
            <Label htmlFor="ban-reason">Reason (optional)</Label>
            <Textarea
              id="ban-reason"
              rows={2}
              maxLength={512}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
            />
          </div>
        )}
      </ConfirmDialog>
    </>
  );
}
