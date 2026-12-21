import { CircleAlert, Crown } from "lucide-react";
import { useState } from "react";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { toast } from "@/shared/lib/toast";
import { Label } from "@/shared/ui/label";
import { Textarea } from "@/shared/ui/textarea";
import { useBanMember, useKickMember, useTransferOwnership } from "../api";
import { guildErrorMessage } from "../lib";
import type { MemberAction } from "../member-actions";

/** Confirms and runs an owner's action on a member: kick, ban (with a reason) or hand over the guild. */
export function MemberActionDialog({
  guildId,
  action,
  onClose,
}: {
  guildId: string;
  action: MemberAction | null;
  onClose: () => void;
}) {
  const [reason, setReason] = useState("");
  const kick = useKickMember(guildId);
  const ban = useBanMember(guildId);
  const transfer = useTransferOwnership(guildId);
  const mutation = action?.kind === "kick" ? kick : action?.kind === "ban" ? ban : transfer;

  const close = () => {
    onClose();
    setReason("");
    kick.reset();
    ban.reset();
    transfer.reset();
  };
  const confirm = () => {
    if (!action) return;
    const done = (show: () => void) => ({
      onSuccess: () => {
        show();
        close();
      },
    });
    if (action.kind === "kick")
      kick.mutate(
        action.userId,
        done(() => toast.success(`${action.name} was kicked`)),
      );
    else if (action.kind === "ban")
      ban.mutate(
        { userId: action.userId, reason: reason.trim() },
        done(() => toast.success(`${action.name} was banned`)),
      );
    else
      transfer.mutate(
        action.userId,
        done(() => toast.owner("Ownership transferred", { description: `${action.name} is the owner now.` })),
      );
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
  );
}
