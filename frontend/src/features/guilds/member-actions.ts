import { createContext, useContext } from "react";

/** What the guild owner can do to another member; each is confirmed in a dialog first. */
export type MemberAction = { kind: "kick" | "ban" | "transfer"; userId: string; name: string };

export type GuildProfiles = {
  guildId: string;
  ownerId: string | undefined;
  /** Opens the confirm dialog of an owner action. */
  onAction: (action: MemberAction) => void;
  /** Opens the signed-in user's settings. */
  onEditProfile: () => void;
};

export const GuildProfilesContext = createContext<GuildProfiles | null>(null);

export function useGuildProfiles(): GuildProfiles {
  const value = useContext(GuildProfilesContext);
  if (!value) throw new Error("Member profiles and actions need a GuildProfilesProvider around them.");
  return value;
}
