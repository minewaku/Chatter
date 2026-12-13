import { Check, Copy, Trash2 } from "lucide-react";
import { useState } from "react";
import { paths } from "@/shared/paths";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { FormAlert } from "@/shared/ui/form-field";
import { Label } from "@/shared/ui/label";
import { type Guild, type Invite, useCreateInvite, useInvites, useRevokeInvite } from "../api";
import { guildErrorMessage } from "../lib";

const expiries = [
  { label: "30 minutes", seconds: 1800 },
  { label: "1 hour", seconds: 3600 },
  { label: "1 day", seconds: 86_400 },
  { label: "7 days", seconds: 604_800 },
  { label: "Never", seconds: 0 },
];
const maxUsesOptions = [0, 1, 5, 10, 25, 100];

const selectClass =
  "border-input bg-transparent focus-visible:ring-ring/50 focus-visible:border-ring h-9 w-full rounded-md border px-3 text-sm outline-none focus-visible:ring-[3px] [&>option]:bg-popover";

function inviteLink(code: string) {
  return `${window.location.origin}${paths.invite(code)}`;
}

function isUsable(invite: Invite) {
  const expired = invite.expiresAt && new Date(invite.expiresAt) <= new Date();
  const usedUp = invite.maxUses != null && (invite.uses ?? 0) >= invite.maxUses;
  return !expired && !usedUp;
}

function CopyButton({ text }: { text: string }) {
  const [copied, setCopied] = useState(false);
  const copy = async () => {
    await navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };
  return (
    <Button type="button" variant="ghost" size="icon" aria-label="Copy invite link" onClick={() => void copy()}>
      {copied ? <Check className="text-online size-4" /> : <Copy className="size-4" />}
    </Button>
  );
}

function InviteRow({ guildId, invite }: { guildId: string; invite: Invite }) {
  const revoke = useRevokeInvite(guildId);
  const code = invite.code ?? "";
  const usable = isUsable(invite);
  const uses = invite.maxUses != null ? `${invite.uses ?? 0}/${invite.maxUses} uses` : `${invite.uses ?? 0} uses`;
  const expires = invite.expiresAt ? `expires ${new Date(invite.expiresAt).toLocaleString()}` : "never expires";
  return (
    <li className="flex items-center gap-2 rounded-md px-2 py-1.5 text-sm" data-testid="invite-row">
      <div className="min-w-0 flex-1">
        <div className={usable ? "font-mono" : "text-muted-foreground font-mono line-through"}>{code}</div>
        <div className="text-muted-foreground text-xs">
          {uses} · {usable ? expires : "no longer usable"}
        </div>
      </div>
      {usable && <CopyButton text={inviteLink(code)} />}
      <Button
        type="button"
        variant="ghost"
        size="icon"
        aria-label={`Revoke invite ${code}`}
        disabled={revoke.isPending}
        onClick={() => revoke.mutate(code)}
      >
        <Trash2 className="size-4" />
      </Button>
    </li>
  );
}

/** Owner only: make invites and see or revoke the existing ones. */
export function InviteDialog({
  guild,
  open,
  onOpenChange,
}: {
  guild: Guild;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const guildId = guild.id ?? "";
  const [expiry, setExpiry] = useState(86_400);
  const [maxUses, setMaxUses] = useState(0);
  const invites = useInvites(guildId, open);
  const create = useCreateInvite(guildId);
  const latest = create.data?.code;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>Invite people to {guild.name}</DialogTitle>
          <DialogDescription>Anyone with the link can join until it expires or is used up.</DialogDescription>
        </DialogHeader>

        <div className="grid grid-cols-2 gap-3">
          <div className="grid gap-2">
            <Label htmlFor="invite-expiry">Expire after</Label>
            <select
              id="invite-expiry"
              className={selectClass}
              value={expiry}
              onChange={(e) => setExpiry(Number(e.target.value))}
            >
              {expiries.map((option) => (
                <option key={option.seconds} value={option.seconds}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>
          <div className="grid gap-2">
            <Label htmlFor="invite-max-uses">Max uses</Label>
            <select
              id="invite-max-uses"
              className={selectClass}
              value={maxUses}
              onChange={(e) => setMaxUses(Number(e.target.value))}
            >
              {maxUsesOptions.map((n) => (
                <option key={n} value={n}>
                  {n === 0 ? "No limit" : n}
                </option>
              ))}
            </select>
          </div>
        </div>
        <FormAlert message={create.isError ? guildErrorMessage(create.error) : undefined} />
        <Button
          type="button"
          disabled={create.isPending}
          onClick={() => create.mutate({ expiresInSeconds: expiry || undefined, maxUses: maxUses || undefined })}
        >
          {create.isPending ? "Creating…" : "Create invite link"}
        </Button>
        {latest && (
          <div className="bg-secondary flex items-center gap-2 rounded-md py-1 pr-1 pl-3">
            <code className="min-w-0 flex-1 truncate text-sm" data-testid="new-invite-link">
              {inviteLink(latest)}
            </code>
            <CopyButton text={inviteLink(latest)} />
          </div>
        )}

        <div className="grid gap-1">
          <div className="text-muted-foreground text-xs font-semibold uppercase">Invites</div>
          {invites.isPending ? (
            <p className="text-muted-foreground text-sm">Loading…</p>
          ) : invites.data?.length ? (
            <ul className="max-h-56 overflow-y-auto">
              {invites.data.map((invite) => (
                <InviteRow key={invite.code} guildId={guildId} invite={invite} />
              ))}
            </ul>
          ) : (
            <p className="text-muted-foreground text-sm">No invites yet.</p>
          )}
        </div>
      </DialogContent>
    </Dialog>
  );
}
