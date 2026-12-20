import { type ReactNode, useMemo, useState } from "react";
import type { Guild } from "../api";
import { GuildProfilesContext, type MemberAction } from "../member-actions";
import { MemberActionDialog } from "./MemberActionDialog";

/**
 * Around everything in a guild that shows members or opens their profile. It holds the confirm dialog of the owner's
 * actions, so the dialog outlives the popover or row it was opened from.
 */
export function GuildProfilesProvider({
  guild,
  onEditProfile,
  children,
}: {
  guild: Guild | undefined;
  onEditProfile: () => void;
  children: ReactNode;
}) {
  const [action, setAction] = useState<MemberAction | null>(null);
  const guildId = guild?.id ?? "";
  const ownerId = guild?.ownerId;
  const value = useMemo(
    () => ({ guildId, ownerId, onAction: setAction, onEditProfile }),
    [guildId, ownerId, onEditProfile],
  );
  return (
    <GuildProfilesContext value={value}>
      {children}
      <MemberActionDialog guildId={guildId} action={action} onClose={() => setAction(null)} />
    </GuildProfilesContext>
  );
}
