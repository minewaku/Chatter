import { Crown, MoreHorizontal } from "lucide-react";
import { useState } from "react";
import { useSession } from "@/shared/api/session";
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
import { useDisplayName } from "../useDisplayName";
import { MemberAvatar } from "./MemberName";

type Action = { kind: "kick" | "ban" | "transfer"; userId: string; name: string };

function MemberRow({
  member,
  canManage,
  onAction,
}: {
  member: Member;
  canManage: boolean;
  onAction: (action: Action) => void;
}) {
  const userId = member.userId ?? "";
  const name = useDisplayName(userId);
  const act = (kind: Action["kind"]) => () => onAction({ kind, userId, name });
  return (
    <li className="group hover:bg-accent/60 flex items-center gap-2 rounded-md px-2 py-1.5" data-testid="member-row">
      <MemberAvatar userId={userId} />
      <span className="min-w-0 flex-1 truncate text-sm">{name}</span>
      {member.owner && <Crown className="text-owner size-4" aria-label="Owner" />}
      {canManage && !member.owner && (
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button
              variant="ghost"
              size="icon-xs"
              aria-label={`Manage ${name}`}
              className="opacity-0 group-hover:opacity-100 focus-visible:opacity-100 data-[state=open]:opacity-100"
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
  const me = useSession((s) => s.userId);
  const isOwner = !!me && guild.ownerId === me;
  const members = useMembers(guildId);
  const [action, setAction] = useState<Action | null>(null);
  const [reason, setReason] = useState("");
  const kick = useKickMember(guildId);
  const ban = useBanMember(guildId);
  const transfer = useTransferOwnership(guildId);
  const mutation = action?.kind === "kick" ? kick : action?.kind === "ban" ? ban : transfer;

  const sorted = [...(members.data ?? [])].sort((a, b) => Number(!!b.owner) - Number(!!a.owner));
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
      <div className="text-muted-foreground mb-2 px-2 text-xs font-semibold uppercase">
        Members{members.data ? ` — ${members.data.length}` : ""}
      </div>
      {members.isError ? (
        <p className="text-muted-foreground px-2 text-sm">Could not load the members.</p>
      ) : (
        <ul className="grid gap-0.5" aria-label="Members">
          {sorted.map((member) => (
            <MemberRow key={member.userId} member={member} canManage={isOwner} onAction={setAction} />
          ))}
        </ul>
      )}
      <ConfirmDialog
        open={!!action}
        onOpenChange={(open) => !open && close()}
        title={copy.title}
        description={copy.text}
        confirmLabel={copy.label}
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
