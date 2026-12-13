import { useProfile } from "./api";
import { displayNameOf } from "./lib";

/** A user's display name from their profile; falls back to the user id while it loads or if it is missing. */
export function useDisplayName(userId: string | undefined): string {
  return displayNameOf(useProfile(userId).data, userId);
}
