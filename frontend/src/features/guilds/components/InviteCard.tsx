import { X } from "lucide-react";
import { useState } from "react";
import { Button } from "@/shared/ui/button";
import type { Guild } from "../api";
import { useIsGuildOwner } from "../useIsGuildOwner";
import { InviteDialog } from "./InviteDialog";

const dismissedKey = (guildId: string) => `chatter.invite-card.dismissed.${guildId}`;

/** The pink "bring your crew in" card at the top of the sidebar: owners only, until they dismiss it. */
export function InviteCard({ guild }: { guild: Guild }) {
  const guildId = guild.id ?? "";
  const isOwner = useIsGuildOwner(guild);
  const [dismissed, setDismissed] = useState(() => localStorage.getItem(dismissedKey(guildId)) === "1");
  const [inviting, setInviting] = useState(false);
  if (!isOwner || dismissed) return null;

  const dismiss = () => {
    localStorage.setItem(dismissedKey(guildId), "1");
    setDismissed(true);
  };

  return (
    <div className="bg-destructive text-ink relative mx-1 mt-1 mb-2 flex flex-col gap-2 rounded-xl p-3.5 max-md:mx-0 max-md:mt-0 max-md:mb-1.5 max-md:rounded-2xl">
      <button
        type="button"
        aria-label="Hide this tip"
        onClick={dismiss}
        className="absolute top-2.5 right-2.5 rounded-sm opacity-70 hover:opacity-100 max-md:top-0 max-md:right-0 max-md:flex max-md:size-11 max-md:items-center max-md:justify-center max-md:opacity-100"
      >
        <X className="size-4" />
      </button>
      <div className="font-display text-[0.9375rem] font-bold max-md:text-base">Bring your crew in</div>
      <div className="text-[0.8125rem] leading-snug">Share an invite link so people can join this guild.</div>
      <Button
        size="sm"
        className="bg-ink hover:bg-ink h-7.5 self-start rounded-md px-3 text-[0.8125rem] font-semibold text-white shadow-none max-md:h-11 max-md:rounded-lg max-md:px-4 max-md:text-sm"
        onClick={() => setInviting(true)}
      >
        Invite people
      </Button>
      <InviteDialog guild={guild} open={inviting} onOpenChange={setInviting} />
    </div>
  );
}
