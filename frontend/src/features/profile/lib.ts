import type { Profile } from "./api";

/** The name to show for a user: the profile's display name, else a short form of the user id. */
export function displayNameOf(profile: Profile | undefined, userId: string | undefined): string {
  return profile?.displayName || (userId ? `User ${userId.slice(-4)}` : "Unknown");
}
