import { useSession } from "@/shared/api/session";
import type { Guild } from "./api";

/** Whether the signed-in user owns the guild; the owner is the only one who can manage it. */
export function useIsGuildOwner(guild: Pick<Guild, "ownerId"> | undefined): boolean {
  const me = useSession((s) => s.userId);
  return !!me && guild?.ownerId === me;
}
