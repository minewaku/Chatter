import { Check, Copy, Plus, Trash2, UserPlus } from "lucide-react";
import { useState } from "react";
import { cn } from "@/shared/lib/utils";
import { toast } from "@/shared/lib/toast";
import { paths } from "@/shared/paths";
import { Button, phoneButtonClass } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { FormAlert } from "@/shared/ui/form-field";
import { Label } from "@/shared/ui/label";
import { NativeSelect } from "@/shared/ui/native-select";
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
    try {
      await navigator.clipboard.writeText(text);
    } catch {
      toast.error("Couldn't copy the link", { description: "Your browser did not allow it. Copy it by hand." });
      return;
    }
    toast.info("Invite link copied", { description: text });
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };
  return (
    <Button
      type="button"
      variant="info"
      size="icon-sm"
      className="max-md:size-11 max-md:rounded-xl"
      aria-label="Copy invite link"
      onClick={() => void copy()}
    >
      {copied ? <Check className="size-4" /> : <Copy className="size-4" />}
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
    <li
      className={cn(
        "flex items-center gap-2.5 rounded-lg px-3 py-2.5 max-md:min-h-16 max-md:gap-1.5 max-md:rounded-xl max-md:py-1.5 max-md:pr-2 max-md:pl-3.5",
        usable ? "bg-background" : "max-md:bg-background",
      )}
      data-testid="invite-row"
    >
      <div className="min-w-0 flex-1">
        <div
          className={cn(
            "text-ui font-mono wrap-anywhere max-md:font-semibold",
            !usable && "text-faint-foreground line-through",
          )}
        >
          {code}
        </div>
        <div className="text-muted-foreground mt-0.5 text-xs max-md:text-[0.8125rem]">
          {uses} · {usable ? expires : "no longer usable"}
        </div>
      </div>
      {usable && <CopyButton text={inviteLink(code)} />}
      <Button
        type="button"
        variant="ghost"
        size="icon-sm"
        className="bg-muted text-pink-soft hover:text-pink-soft max-md:size-11 max-md:rounded-xl max-md:bg-transparent"
        aria-label={`Revoke invite ${code}`}
        disabled={revoke.isPending}
        onClick={() =>
          revoke.mutate(code, {
            onSuccess: () => toast.success("Invite revoked", { description: `${code} no longer works.` }),
            onError: (error) => toast.error("Couldn't revoke the invite", { description: guildErrorMessage(error) }),
          })
        }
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
      <DialogContent>
        <DialogHeader icon={<UserPlus />} tone="info">
          <DialogTitle>Invite people to {guild.name}</DialogTitle>
          <DialogDescription>Anyone with the link can join until it expires or is used up.</DialogDescription>
        </DialogHeader>

        <div className="grid grid-cols-2 gap-3">
          <div className="grid gap-2">
            <Label htmlFor="invite-expiry">Expire after</Label>
            <NativeSelect id="invite-expiry" value={expiry} onChange={(e) => setExpiry(Number(e.target.value))}>
              {expiries.map((option) => (
                <option key={option.seconds} value={option.seconds}>
                  {option.label}
                </option>
              ))}
            </NativeSelect>
          </div>
          <div className="grid gap-2">
            <Label htmlFor="invite-max-uses">Max uses</Label>
            <NativeSelect id="invite-max-uses" value={maxUses} onChange={(e) => setMaxUses(Number(e.target.value))}>
              {maxUsesOptions.map((n) => (
                <option key={n} value={n}>
                  {n === 0 ? "No limit" : n}
                </option>
              ))}
            </NativeSelect>
          </div>
        </div>
        <FormAlert message={create.isError ? guildErrorMessage(create.error) : undefined} />
        <Button
          type="button"
          size="lg"
          className={phoneButtonClass}
          disabled={create.isPending}
          onClick={() => create.mutate({ expiresInSeconds: expiry || undefined, maxUses: maxUses || undefined })}
        >
          <Plus strokeWidth={2.6} aria-hidden />
          {create.isPending ? "Creating…" : "Create invite link"}
        </Button>
        {latest && (
          <div className="bg-success-surface text-primary flex items-center gap-2 rounded-lg py-1.5 pr-1.5 pl-3">
            <code className="min-w-0 flex-1 truncate text-sm" data-testid="new-invite-link">
              {inviteLink(latest)}
            </code>
            <CopyButton text={inviteLink(latest)} />
          </div>
        )}

        <div className="grid min-w-0 gap-2">
          <div className="text-faint-foreground text-[0.6875rem] font-bold tracking-[0.08em] uppercase max-md:text-xs">
            Invites
          </div>
          {invites.isPending ? (
            <p className="text-muted-foreground text-sm">Loading…</p>
          ) : invites.data?.length ? (
            <ul className="grid gap-1 max-md:gap-2 md:max-h-56 md:overflow-y-auto">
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
